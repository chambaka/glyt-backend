package tz.co.chambaka.glyt.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tz.co.chambaka.glyt.config.AppProperties;
import tz.co.chambaka.glyt.domain.Bag;
import tz.co.chambaka.glyt.domain.Booking;
import tz.co.chambaka.glyt.domain.CaseBag;
import tz.co.chambaka.glyt.domain.CustomerAccount;
import tz.co.chambaka.glyt.domain.SupportCase;
import tz.co.chambaka.glyt.domain.UserAccount;
import tz.co.chambaka.glyt.domain.enums.OpsEnums.CaseStatus;
import tz.co.chambaka.glyt.domain.enums.OpsEnums.Priority;
import tz.co.chambaka.glyt.domain.enums.Role;
import tz.co.chambaka.glyt.repo.BagRepository;
import tz.co.chambaka.glyt.repo.BookingRepository;
import tz.co.chambaka.glyt.repo.CaseBagRepository;
import tz.co.chambaka.glyt.repo.SupportCaseRepository;
import tz.co.chambaka.glyt.repo.UserAccountRepository;
import tz.co.chambaka.glyt.security.AuthUser;
import tz.co.chambaka.glyt.security.CurrentUser;
import tz.co.chambaka.glyt.web.ApiException;
import tz.co.chambaka.glyt.web.dto.GlytDtos.LostAndFoundRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.LostAndFoundResponse;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

@Service
public class LostAndFoundService {

    private static final String CATEGORY = "LOST_AND_FOUND";
    private static final String TEMPLATE = "LOST_AND_FOUND_SUBMITTED";
    private static final int MAX_TEXT = 2000;
    private static final int MAX_DESCRIPTION = 3500;
    private static final Duration RATE_WINDOW = Duration.ofMinutes(10);
    private static final int RATE_MAX = 3;
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private final SupportCaseRepository cases;
    private final CaseBagRepository caseBags;
    private final BagRepository bags;
    private final BookingRepository bookings;
    private final UserAccountRepository users;
    private final CodeGenerator codes;
    private final NotificationService notifications;
    private final CustomerAuthService customerAuth;
    private final AppProperties properties;
    private final ObjectMapper json;
    private final ConcurrentHashMap<String, RateWindow> rateLimits = new ConcurrentHashMap<>();

    public LostAndFoundService(
            SupportCaseRepository cases,
            CaseBagRepository caseBags,
            BagRepository bags,
            BookingRepository bookings,
            UserAccountRepository users,
            CodeGenerator codes,
            NotificationService notifications,
            CustomerAuthService customerAuth,
            AppProperties properties,
            ObjectMapper json
    ) {
        this.cases = cases;
        this.caseBags = caseBags;
        this.bags = bags;
        this.bookings = bookings;
        this.users = users;
        this.codes = codes;
        this.notifications = notifications;
        this.customerAuth = customerAuth;
        this.properties = properties;
        this.json = json;
    }

    @Transactional
    public LostAndFoundResponse submit(LostAndFoundRequest request, String clientIp) {
        if (request == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Request body is required.");
        }
        if (Texts.optional(request.honeypot()) != null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Unable to submit report.");
        }
        if (request.consent() == null || !request.consent()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Consent is required to submit a Lost & Found report.");
        }

        String fullName = cleanRequired(request.fullName(), "Full name", 120);
        String phone = cleanRequired(request.phone(), "Phone", 40);
        String email = cleanRequired(request.email(), "Email", 160).toLowerCase(Locale.ROOT);
        if (!EMAIL.matcher(email).matches()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Email looks invalid.");
        }
        if (phone.replaceAll("[^0-9+]", "").length() < 7) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Phone looks invalid.");
        }

        String lastSeen = cleanRequired(request.lastSeenLocation(), "Last seen location", 120);
        String bagDescription = cleanRequired(request.bagDescription(), "Bag description", MAX_TEXT);
        String photoNote = cleanOptional(request.photoNote(), MAX_TEXT);
        String details = cleanOptional(request.details(), MAX_TEXT);

        String bagCode = cleanOptional(request.bagCode(), 40);
        String bookingNumber = cleanOptional(request.bookingNumber(), 40);
        String travelDate = cleanOptional(request.travelDate(), 32);
        String airlineFlight = cleanOptional(request.airlineFlight(), 80);
        String arrivalDate = cleanOptional(request.arrivalDate(), 32);
        String hotelName = cleanOptional(request.hotelName(), 160);

        // One form for everyone; path is derived for CX triage labels (legacy clients may still send GOLYT/NON_GOLYT).
        String requestedPath = Texts.optional(request.path());
        String path;
        if (requestedPath != null) {
            path = requestedPath.trim().toUpperCase(Locale.ROOT);
            if (!"GOLYT".equals(path) && !"NON_GOLYT".equals(path) && !"UNIFIED".equals(path)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Path must be UNIFIED, GOLYT, or NON_GOLYT.");
            }
        } else {
            path = "UNIFIED";
        }
        if ("UNIFIED".equals(path)) {
            path = (bagCode != null || bookingNumber != null) ? "GOLYT" : "NON_GOLYT";
        }

        enforceRateLimit(email, clientIp);

        Bag matchedBag = null;
        Booking matchedBooking = null;
        if (bagCode != null) {
            matchedBag = bags.findByCodeIgnoreCase(bagCode).orElse(null);
        }
        if (bookingNumber != null) {
            matchedBooking = bookings.findByBookingNumberIgnoreCase(bookingNumber).orElse(null);
        }
        if (matchedBag != null && matchedBooking == null) {
            matchedBooking = matchedBag.getBooking();
        }
        if (matchedBag == null && matchedBooking != null) {
            var linked = bags.findByBookingId(matchedBooking.getId());
            if (!linked.isEmpty()) {
                matchedBag = linked.getFirst();
            }
        }

        Priority priority = matchedBag != null ? Priority.HIGH : Priority.NORMAL;
        Instant now = Instant.now();

        SupportCase row = new SupportCase();
        row.setCaseNumber(codes.next("case", "CX-", 6));
        row.setCategory(CATEGORY);
        row.setPriority(priority);
        row.setStatus(CaseStatus.OPEN);
        row.setDescription(buildDescription(
                path, fullName, phone, email, lastSeen, bagDescription, photoNote, details,
                bagCode, bookingNumber, travelDate, airlineFlight, arrivalDate, hotelName,
                matchedBag != null, matchedBooking != null
        ));
        if (matchedBooking != null) {
            row.setBooking(matchedBooking);
            row.setCustomer(matchedBooking.getCustomer());
        }
        if (matchedBag != null) {
            row.setCustomer(matchedBag.getCustomer());
            if (row.getBooking() == null) {
                row.setBooking(matchedBag.getBooking());
            }
        }
        CustomerAccount signedIn = maybeCustomerAccount();
        if (row.getCustomer() == null && signedIn != null && signedIn.getCustomer() != null) {
            row.setCustomer(signedIn.getCustomer());
        }
        row.setDueAt(defaultDue(priority, now));
        cases.save(row);
        if (matchedBag != null) {
            CaseBag link = new CaseBag();
            link.setSupportCase(row);
            link.setBag(matchedBag);
            caseBags.save(link);
        }

        notifyOps(row, path, fullName, email, phone, matchedBag != null);
        return new LostAndFoundResponse(
                row.getCaseNumber(),
                "We received your Lost & Found report. A GoLyt CX officer will follow up."
        );
    }

    private void notifyOps(SupportCase row, String path, String fullName, String email, String phone, boolean bagMatched) {
        ObjectNode payload = json.createObjectNode();
        payload.put("caseNumber", row.getCaseNumber());
        payload.put("path", path);
        payload.put("fullName", fullName);
        payload.put("email", email);
        payload.put("phone", phone);
        payload.put("priority", row.getPriority().name());
        payload.put("bagMatched", bagMatched);
        String payloadJson = payload.toString();

        users.findByRoleAndActiveTrueOrderByFullName(Role.CX_OFFICER).stream()
                .map(UserAccount::getEmail)
                .filter(e -> e != null && !e.isBlank())
                .distinct()
                .forEach(e -> notifications.enqueue("EMAIL", e, TEMPLATE, payloadJson));
        users.findByRoleAndActiveTrueOrderByFullName(Role.ADMIN).stream()
                .map(UserAccount::getEmail)
                .filter(e -> e != null && !e.isBlank())
                .distinct()
                .forEach(e -> notifications.enqueue("EMAIL", e, TEMPLATE, payloadJson));

        String smsTo = properties.ops() != null ? properties.ops().pickupPhone() : null;
        if (smsTo != null && !smsTo.isBlank()) {
            notifications.enqueue("SMS", smsTo, TEMPLATE, payloadJson);
        }
    }

    private String buildDescription(
            String path,
            String fullName,
            String phone,
            String email,
            String lastSeen,
            String bagDescription,
            String photoNote,
            String details,
            String bagCode,
            String bookingNumber,
            String travelDate,
            String airlineFlight,
            String arrivalDate,
            String hotelName,
            boolean bagMatched,
            boolean bookingMatched
    ) {
        StringBuilder sb = new StringBuilder();
        sb.append("Lost & Found report (").append(path).append(")\n");
        sb.append("Reporter: ").append(fullName).append("\n");
        sb.append("Phone: ").append(phone).append("\n");
        sb.append("Email: ").append(email).append("\n");
        sb.append("Last seen: ").append(lastSeen).append("\n");
        sb.append("Bag description: ").append(bagDescription).append("\n");
        if (photoNote != null) {
            sb.append("Photo note: ").append(photoNote).append("\n");
        }
        sb.append("Bag code provided: ").append(nullToDash(bagCode))
                .append(bagMatched ? " (matched)" : "").append("\n");
        sb.append("Booking number provided: ").append(nullToDash(bookingNumber))
                .append(bookingMatched ? " (matched)" : "").append("\n");
        sb.append("Travel date: ").append(nullToDash(travelDate)).append("\n");
        sb.append("Airline / flight: ").append(nullToDash(airlineFlight)).append("\n");
        sb.append("Arrival date: ").append(nullToDash(arrivalDate)).append("\n");
        sb.append("Hotel / stay: ").append(nullToDash(hotelName)).append("\n");
        if (details != null) {
            sb.append("Details: ").append(details).append("\n");
        }
        String text = sb.toString().trim();
        if (text.length() > MAX_DESCRIPTION) {
            return text.substring(0, MAX_DESCRIPTION);
        }
        return text;
    }

    private void enforceRateLimit(String email, String clientIp) {
        Instant cutoff = Instant.now().minus(RATE_WINDOW);
        rateLimits.entrySet().removeIf(e -> e.getValue().windowStart().isBefore(cutoff));
        String key = email + "|" + (clientIp == null || clientIp.isBlank() ? "unknown" : clientIp.trim());
        RateWindow window = rateLimits.compute(key, (k, existing) -> {
            Instant now = Instant.now();
            if (existing == null || existing.windowStart().isBefore(cutoff)) {
                return new RateWindow(now, 1);
            }
            return new RateWindow(existing.windowStart(), existing.count() + 1);
        });
        if (window.count() > RATE_MAX) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Too many reports. Please try again later.");
        }
    }

    private CustomerAccount maybeCustomerAccount() {
        try {
            AuthUser principal = CurrentUser.get();
            if (principal.role() != Role.CUSTOMER) {
                return null;
            }
            return customerAuth.requireAccount();
        } catch (ApiException ex) {
            return null;
        }
    }

    private static Instant defaultDue(Priority priority, Instant createdAt) {
        Duration sla = switch (priority) {
            case CRITICAL -> Duration.ofHours(2);
            case HIGH -> Duration.ofHours(8);
            case NORMAL -> Duration.ofHours(24);
        };
        return createdAt.plus(sla);
    }

    private static String cleanRequired(String value, String label, int max) {
        String cleaned = cleanOptional(Texts.required(value, label), max);
        if (cleaned == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, label + " is required.");
        }
        return cleaned;
    }

    private static String cleanOptional(String value, int max) {
        String trimmed = Texts.optional(value);
        if (trimmed == null) {
            return null;
        }
        String stripped = stripHtml(trimmed);
        if (stripped.isBlank()) {
            return null;
        }
        if (stripped.length() > max) {
            return stripped.substring(0, max);
        }
        return stripped;
    }

    private static String stripHtml(String value) {
        return value.replaceAll("(?is)<[^>]*>", "").trim();
    }

    private static String nullToDash(String value) {
        return value == null || value.isBlank() ? "—" : value;
    }

    private record RateWindow(Instant windowStart, int count) {}
}
