package tz.co.chambaka.glyt.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;
import tz.co.chambaka.glyt.config.AppProperties;
import tz.co.chambaka.glyt.domain.Booking;
import tz.co.chambaka.glyt.domain.Customer;
import tz.co.chambaka.glyt.domain.Partner;
import tz.co.chambaka.glyt.domain.PaymentTransaction;
import tz.co.chambaka.glyt.domain.Quotation;
import tz.co.chambaka.glyt.domain.UserAccount;
import tz.co.chambaka.glyt.domain.enums.PartnerLicenceStatus;
import tz.co.chambaka.glyt.domain.enums.PartnerStatus;
import tz.co.chambaka.glyt.domain.enums.Role;
import tz.co.chambaka.glyt.repo.BookingRepository;
import tz.co.chambaka.glyt.repo.CustomerRepository;
import tz.co.chambaka.glyt.repo.PartnerPasswordResetTokenRepository;
import tz.co.chambaka.glyt.repo.PartnerRepository;
import tz.co.chambaka.glyt.repo.PartnerUserRepository;
import tz.co.chambaka.glyt.repo.PaymentTransactionRepository;
import tz.co.chambaka.glyt.repo.QuotationRepository;
import tz.co.chambaka.glyt.service.PhotoService.StoredFile;
import tz.co.chambaka.glyt.storage.ObjectStore;
import tz.co.chambaka.glyt.web.ApiException;
import tz.co.chambaka.glyt.web.dto.GlytDtos.BookingView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PartnerAssignRateRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PartnerCreateRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PartnerCustomerView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PartnerDashboardView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PartnerLicenceRejectRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PartnerProfileUpdateRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PartnerRegisterRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PartnerView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PaymentView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.QuotationView;

import java.io.IOException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class PartnerService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final PartnerRepository partners;
    private final PartnerUserRepository partnerUsers;
    private final PartnerPasswordResetTokenRepository resetTokens;
    private final BookingRepository bookings;
    private final CustomerRepository customers;
    private final QuotationRepository quotations;
    private final PaymentTransactionRepository payments;
    private final PricingSettingsService pricing;
    private final PartnerAuthService auth;
    private final CustomerBookingService bookingViews;
    private final CodeGenerator codes;
    private final PasswordEncoder passwords;
    private final StaffContext staff;
    private final ObjectStore objects;
    private final NotificationService notifications;
    private final AppProperties properties;
    private final ObjectMapper json;

    public PartnerService(
            PartnerRepository partners,
            PartnerUserRepository partnerUsers,
            PartnerPasswordResetTokenRepository resetTokens,
            BookingRepository bookings,
            CustomerRepository customers,
            QuotationRepository quotations,
            PaymentTransactionRepository payments,
            PricingSettingsService pricing,
            PartnerAuthService auth,
            CustomerBookingService bookingViews,
            CodeGenerator codes,
            PasswordEncoder passwords,
            StaffContext staff,
            ObjectStore objects,
            NotificationService notifications,
            AppProperties properties,
            ObjectMapper json
    ) {
        this.partners = partners;
        this.partnerUsers = partnerUsers;
        this.resetTokens = resetTokens;
        this.bookings = bookings;
        this.customers = customers;
        this.quotations = quotations;
        this.payments = payments;
        this.pricing = pricing;
        this.auth = auth;
        this.bookingViews = bookingViews;
        this.codes = codes;
        this.passwords = passwords;
        this.staff = staff;
        this.objects = objects;
        this.notifications = notifications;
        this.properties = properties;
        this.json = json;
    }

    @Transactional(readOnly = true)
    public List<PartnerView> list() {
        staff.require(Role.ADMIN);
        return partners.findAll().stream().map(PartnerService::toView).toList();
    }

    @Transactional(readOnly = true)
    public PartnerView get(Long id) {
        staff.require(Role.ADMIN);
        return toView(requirePartner(id));
    }

    @Transactional
    public PartnerView create(PartnerCreateRequest request) {
        staff.require(Role.ADMIN);
        Partner partner = new Partner();
        applyCore(partner, request.legalName(), request.country(), request.contactPerson(),
                request.email(), request.phone(), request.registrationDetails());
        partner.setPasswordHash(passwords.encode(Texts.password(request.password(), partner.getEmail(), partner.getLegalName())));
        partner.setReferralCode(resolveReferralCode(request.referralCode()));
        if (request.wholesaleRateMinor() != null) {
            if (request.wholesaleRateMinor() <= 0) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Wholesale rate must be positive.");
            }
            partner.setWholesaleRateMinor(request.wholesaleRateMinor());
        }
        if (request.currency() != null && !request.currency().isBlank()) {
            partner.setCurrency(request.currency().trim().toUpperCase(Locale.ROOT));
        }
        PartnerStatus status = parseStatus(request.status(), PartnerStatus.ACTIVATED);
        partner.setStatus(status);
        partner.setActive(status != PartnerStatus.DISABLED);
        if (status == PartnerStatus.ACTIVATED) {
            partner.setLicenceStatus(PartnerLicenceStatus.APPROVED);
        } else {
            partner.setLicenceStatus(PartnerLicenceStatus.NONE);
        }
        partners.save(partner);
        return toView(partner);
    }

    @Transactional
    public PartnerView register(PartnerRegisterRequest request) {
        Partner partner = new Partner();
        applyCore(partner, request.legalName(), request.country(), request.contactPerson(),
                request.email(), request.phone(), request.registrationDetails());
        partner.setPasswordHash(passwords.encode(Texts.password(request.password(), partner.getEmail(), partner.getLegalName())));
        partner.setReferralCode(generateReferralCode());
        partner.setStatus(PartnerStatus.PENDING);
        partner.setLicenceStatus(PartnerLicenceStatus.NONE);
        partner.setActive(true);
        partners.save(partner);
        enqueuePartnerEmail(partner, "PARTNER_WELCOME");
        return toView(partner);
    }

    @Transactional
    public PartnerView approve(Long id) {
        staff.require(Role.ADMIN);
        Partner partner = requirePartner(id);
        partner.setStatus(PartnerStatus.APPROVED);
        partner.setActive(true);
        if (partner.getLicenceStatus() == null) {
            partner.setLicenceStatus(PartnerLicenceStatus.NONE);
        }
        partners.save(partner);
        return toView(partner);
    }

    @Transactional
    public PartnerView uploadLicence(MultipartFile file) {
        Partner partner = auth.requirePartner();
        if (partner.getStatus() != PartnerStatus.APPROVED) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Business licence upload is only available after partner approval and before activation.");
        }
        if (file == null || file.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "A business licence file is required.");
        }
        String contentType = file.getContentType() == null ? "" : file.getContentType().toLowerCase(Locale.ROOT);
        String ext = licenceExtensionFor(contentType, file.getOriginalFilename());
        String key = "partners/" + partner.getId() + "/licence-" + UUID.randomUUID() + "." + ext;
        try {
            objects.put(key, file.getBytes(), contentType.isBlank() ? "application/octet-stream" : contentType);
        } catch (IOException ex) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "The licence file could not be saved.");
        }
        partner.setLicenceObjectKey(key);
        String original = file.getOriginalFilename();
        partner.setLicenceFileName(original == null || original.isBlank() ? "licence." + ext : original);
        partner.setLicenceContentType(contentType.isBlank() ? "application/octet-stream" : contentType);
        partner.setLicenceUploadedAt(Instant.now());
        partner.setLicenceStatus(PartnerLicenceStatus.SUBMITTED);
        partner.setLicenceRejectionReason(null);
        partner.setLicenceReviewedAt(null);
        partner.setLicenceReviewedBy(null);
        partners.save(partner);
        return toView(partner);
    }

    @Transactional(readOnly = true)
    public StoredFile loadOwnLicence() {
        Partner partner = auth.requirePartner();
        return loadLicenceFile(partner);
    }

    @Transactional(readOnly = true)
    public StoredFile loadLicenceForAdmin(Long id) {
        staff.require(Role.ADMIN);
        return loadLicenceFile(requirePartner(id));
    }

    @Transactional
    public PartnerView approveLicence(Long id) {
        staff.require(Role.ADMIN);
        UserAccount actor = staff.account();
        Partner partner = requirePartner(id);
        if (partner.getStatus() != PartnerStatus.APPROVED) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Only APPROVED partners can be activated via licence review.");
        }
        if (partner.getLicenceObjectKey() == null || partner.getLicenceObjectKey().isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Partner has not uploaded a business licence yet.");
        }
        partner.setLicenceStatus(PartnerLicenceStatus.APPROVED);
        partner.setLicenceRejectionReason(null);
        partner.setLicenceReviewedAt(Instant.now());
        partner.setLicenceReviewedBy(actor.getFullName());
        partner.setStatus(PartnerStatus.ACTIVATED);
        partner.setActive(true);
        partners.save(partner);
        enqueuePartnerEmail(partner, "PARTNER_ACTIVATED");
        return toView(partner);
    }

    @Transactional
    public PartnerView rejectLicence(Long id, PartnerLicenceRejectRequest request) {
        staff.require(Role.ADMIN);
        UserAccount actor = staff.account();
        Partner partner = requirePartner(id);
        if (partner.getStatus() != PartnerStatus.APPROVED) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Licence rejection applies to APPROVED partners awaiting activation.");
        }
        String reason = Texts.required(request == null ? null : request.reason(), "Rejection reason");
        if (reason.length() > 1000) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Rejection reason must be at most 1000 characters.");
        }
        if (partner.getLicenceObjectKey() == null || partner.getLicenceObjectKey().isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Partner has not uploaded a business licence yet.");
        }
        partner.setLicenceStatus(PartnerLicenceStatus.REJECTED);
        partner.setLicenceRejectionReason(reason);
        partner.setLicenceReviewedAt(Instant.now());
        partner.setLicenceReviewedBy(actor.getFullName());
        partner.setStatus(PartnerStatus.APPROVED);
        partner.setActive(true);
        partners.save(partner);
        return toView(partner);
    }

    @Transactional
    public PartnerView disable(Long id) {
        staff.require(Role.ADMIN);
        Partner partner = requirePartner(id);
        partner.setStatus(PartnerStatus.DISABLED);
        partner.setActive(false);
        partner.setTokenVersion(partner.getTokenVersion() + 1);
        partners.save(partner);
        return toView(partner);
    }

    @Transactional
    public void delete(Long id) {
        staff.require(Role.ADMIN);
        Partner partner = requirePartner(id);
        long bookingCount = bookings.countByPartnerId(id);
        if (bookingCount > 0) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "Cannot delete " + partner.getLegalName() + ": "
                            + bookingCount + " booking(s) still reference it. Disable instead."
            );
        }
        resetTokens.deleteByPartnerId(id);
        partnerUsers.deleteByPartnerId(id);
        partners.delete(partner);
    }

    @Transactional
    public PartnerView assignRate(Long id, PartnerAssignRateRequest request) {
        staff.require(Role.ADMIN);
        if (request.wholesaleRateMinor() == null || request.wholesaleRateMinor() <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Wholesale rate must be a positive amount in minor units.");
        }
        Partner partner = requirePartner(id);
        partner.setWholesaleRateMinor(request.wholesaleRateMinor());
        if (request.currency() != null && !request.currency().isBlank()) {
            partner.setCurrency(request.currency().trim().toUpperCase(Locale.ROOT));
        }
        partners.save(partner);
        return toView(partner);
    }

    @Transactional
    public PartnerView updateProfile(PartnerProfileUpdateRequest request) {
        Partner partner = auth.requirePartner();
        partner.setDisplayName(Texts.required(request.displayName(), "Display name"));
        partner.setContactPerson(Texts.required(request.contactPerson(), "Contact person"));
        partner.setPhone(Texts.required(request.phone(), "Phone"));
        String brand = request.brandPrimary() == null ? "" : request.brandPrimary().trim();
        if (brand.isEmpty()) {
            partner.setBrandPrimary(null);
        } else if (!brand.matches("^#([0-9a-fA-F]{3}|[0-9a-fA-F]{6})$")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Brand colour must be a hex value like #062B4F.");
        } else {
            partner.setBrandPrimary(brand);
        }
        partners.save(partner);
        return toView(partner);
    }

    @Transactional(readOnly = true)
    public List<BookingView> myBookings() {
        Partner partner = auth.requireActivatedPartner();
        return bookings.findByPartnerIdOrderByCreatedAtDesc(partner.getId()).stream()
                .map(booking -> bookingViews.getBooking(booking.getId()))
                .toList();
    }

    @Transactional(readOnly = true)
    public PartnerDashboardView dashboard() {
        Partner partner = auth.requireActivatedPartner();
        List<Booking> rows = bookings.findByPartnerIdOrderByCreatedAtDesc(partner.getId());
        long bookingCount = rows.size();
        long bagEstimate = rows.stream()
                .mapToLong(b -> b.getEstimatedBagCount() == null ? 0L : b.getEstimatedBagCount().longValue())
                .sum();
        List<PaymentTransaction> txs = payments.findByBookingPartnerIdOrderByCreatedAtDesc(partner.getId());
        Set<Long> paidBookingIds = new LinkedHashSet<>();
        long totalPaidMinor = 0L;
        for (PaymentTransaction tx : txs) {
            if (!"SUCCEEDED".equals(tx.getStatus())) {
                continue;
            }
            totalPaidMinor += tx.getAmountMinor();
            if (tx.getBooking() != null) {
                paidBookingIds.add(tx.getBooking().getId());
            }
        }
        return new PartnerDashboardView(bookingCount, paidBookingIds.size(), bagEstimate, totalPaidMinor);
    }

    @Transactional(readOnly = true)
    public List<PartnerCustomerView> myCustomers() {
        Partner partner = auth.requireActivatedPartner();
        Map<Long, PartnerCustomerView> distinct = new LinkedHashMap<>();
        for (Booking booking : bookings.findByPartnerIdOrderByCreatedAtDesc(partner.getId())) {
            Customer customer = booking.getCustomer();
            if (customer == null || distinct.containsKey(customer.getId())) {
                continue;
            }
            distinct.put(customer.getId(), new PartnerCustomerView(
                    customer.getId(),
                    customer.getFullName(),
                    customer.getEmail(),
                    customer.getPhone()
            ));
        }
        return new ArrayList<>(distinct.values());
    }

    @Transactional(readOnly = true)
    public List<PaymentView> myPayments() {
        Partner partner = auth.requireActivatedPartner();
        return payments.findByBookingPartnerIdOrderByCreatedAtDesc(partner.getId()).stream()
                .map(PartnerService::toPaymentView)
                .toList();
    }

    @Transactional
    public QuotationView createWholesaleQuote(Partner partner, int bagCount) {
        return toQuote(buildWholesaleQuote(partner, bagCount));
    }

    private Quotation buildWholesaleQuote(Partner partner, int bagCount) {
        return buildWholesaleQuote(partner, bagCount, null);
    }

    private Quotation buildWholesaleQuote(Partner partner, int bagCount, Double estimatedWeightKgPerBag) {
        if (bagCount < 1) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "bagCount must be at least 1.");
        }
        var settings = pricing.require();
        long unit = partner.getWholesaleRateMinor() != null && partner.getWholesaleRateMinor() > 0
                ? partner.getWholesaleRateMinor()
                : settings.getWholesaleAmountMinor();
        if (unit <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Business Partner pricing is not configured.");
        }
        long excessKg = QuoteMath.excessKgTotal(bagCount, estimatedWeightKgPerBag);
        long excessAmount = QuoteMath.excessAmountMinor(excessKg, settings.getExcessPerKgMinor());
        long base = QuoteMath.baseAmountMinor(unit, bagCount);
        long total = QuoteMath.totalAmountMinor(base, excessAmount);
        Quotation quotation = new Quotation();
        quotation.setCurrency(settings.getCurrency());
        quotation.setAmountMinor(total);
        quotation.setBagCount(bagCount);
        quotation.setExpiresAt(Instant.now().plus(48, ChronoUnit.HOURS));
        Instant createdAt = Instant.now();
        quotation.setCreatedAt(createdAt);
        try {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("unitRateMinor", unit);
            payload.put("unitAmountMinor", unit);
            payload.put("bagCount", bagCount);
            payload.put("currency", quotation.getCurrency());
            payload.put("baseAmountMinor", base);
            payload.put("excessKg", excessKg);
            payload.put("excessPerKgMinor", settings.getExcessPerKgMinor());
            payload.put("excessAmountMinor", excessAmount);
            payload.put("estimatedWeightKgPerBag", estimatedWeightKgPerBag);
            payload.put("totalAmountMinor", total);
            payload.put("rateLabel", "WHOLESALE");
            payload.put("productCode", "WHOLESALE");
            payload.put("productName", "Business Partner transfer");
            payload.put("partnerId", partner.getId());
            payload.put("createdAt", createdAt.toString());
            quotation.setPayloadJson(json.writeValueAsString(payload));
        } catch (Exception ex) {
            quotation.setPayloadJson(null);
        }
        return quotations.save(quotation);
    }

    @Transactional
    public BookingView createBooking(PartnerBookingRequestAdapter request) {
        Partner partner = auth.requireActivatedPartner();
        if (!Boolean.TRUE.equals(request.termsAccepted())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "You must accept the terms to create a booking.");
        }
        if (!Boolean.TRUE.equals(request.personalEffectsDeclared())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "You must declare that bags contain personal effects only.");
        }

        Quotation quotation;
        if (request.quotationId() != null) {
            quotation = quotations.findById(request.quotationId())
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Quotation was not found."));
        } else {
            int bags = request.bagCount() == null ? 1 : request.bagCount();
            quotation = buildWholesaleQuote(partner, bags, request.estimatedWeightKgPerBag());
        }
        if (quotation.getExpiresAt() != null && quotation.getExpiresAt().isBefore(Instant.now())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Quotation has expired.");
        }

        Customer customer = upsertTraveller(
                request.travellerFullName(),
                request.travellerPhone(),
                request.travellerEmail(),
                request.travellerNationality(),
                request.travellerPassportNumber(),
                request.countryOfResidence()
        );

        Booking booking = new Booking();
        booking.setBookingNumber(codes.next("booking", "BK-", 6));
        booking.setCustomer(customer);
        booking.setQuotation(quotation);
        booking.setPartner(partner);
        booking.setStatus("PENDING_PAYMENT");
        booking.setInternationalArrivalFlight(Texts.required(request.internationalArrivalFlight(), "International arrival flight"));
        BagTravelWindow.applyStayDates(booking, request.kiaArrivalDate(), request.zanzibarTravelDate(), request.zanzibarDepartureDate());
        booking.setZanzibarFlight(Texts.optional(request.zanzibarFlight()));
        booking.setTourOperator(Texts.optional(request.tourOperator()));
        booking.setBookingReference(Texts.optional(request.bookingReference()));
        booking.setZanzibarHotel(Texts.required(request.zanzibarHotel(), "Zanzibar hotel"));
        booking.setNotes(Texts.optional(request.notes()));
        Integer estimatedBags = request.estimatedBagCount() != null ? request.estimatedBagCount() : quotation.getBagCount();
        CustomerBookingService.applyAcquisition(
                booking,
                "PARTNER",
                "partner-portal",
                partner.getReferralCode(),
                estimatedBags,
                request.estimatedWeightKgPerBag(),
                request.countryOfResidence(),
                request.termsAccepted(),
                request.personalEffectsDeclared(),
                "PARTNER"
        );
        applyCommercialFields(booking, request.packageMode(), request.guestFacingAmountMinor(), request.guestFacingCurrency());
        bookings.save(booking);
        return bookingViews.getBooking(booking.getId());
    }

    private static void applyCommercialFields(Booking booking, String packageMode, Long guestFacingAmountMinor, String guestFacingCurrency) {
        String mode = Texts.optional(packageMode);
        if (mode != null) {
            String normalized = mode.trim().toUpperCase(Locale.ROOT);
            if (!"INCLUDED".equals(normalized) && !"OPTIONAL_UPGRADE".equals(normalized)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "packageMode must be INCLUDED or OPTIONAL_UPGRADE.");
            }
            booking.setPackageMode(normalized);
        }
        if (guestFacingAmountMinor != null) {
            if (guestFacingAmountMinor < 0) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "guestFacingAmountMinor must be zero or positive.");
            }
            booking.setGuestFacingAmountMinor(guestFacingAmountMinor);
        }
        String currency = Texts.optional(guestFacingCurrency);
        if (currency != null) {
            String normalized = currency.trim().toUpperCase(Locale.ROOT);
            if (normalized.length() != 3) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "guestFacingCurrency must be a 3-letter code.");
            }
            booking.setGuestFacingCurrency(normalized);
        }
    }

    @Transactional(readOnly = true)
    public String resolveReferralCodeIfKnown(String raw) {
        String code = Texts.optional(raw);
        if (code == null) {
            return null;
        }
        return partners.findByReferralCodeIgnoreCase(code.trim())
                .filter(partner -> partner.getStatus().isActivated() && partner.isActive())
                .map(Partner::getReferralCode)
                .orElse(null);
    }

    private Customer upsertTraveller(
            String fullName,
            String phone,
            String email,
            String nationalityRaw,
            String passportRaw,
            String countryOfResidence
    ) {
        String nationality = Texts.required(nationalityRaw, "Nationality").trim().toUpperCase(Locale.ROOT);
        String passport = Texts.required(passportRaw, "Passport number").trim().toUpperCase(Locale.ROOT);
        Customer customer = customers.findByPassportNumberIgnoreCaseAndNationalityIgnoreCase(passport, nationality)
                .orElseGet(() -> {
                    Customer created = new Customer();
                    created.setCustomerNumber(codes.next("customer", "CU-", 6));
                    created.setPassportNumber(passport);
                    created.setNationality(nationality);
                    return created;
                });
        customer.setFullName(Texts.required(fullName, "Traveller full name"));
        customer.setPhone(Texts.required(phone, "Traveller phone"));
        customer.setEmail(Texts.required(email, "Traveller email"));
        customer.setNationality(nationality);
        customer.setPassportNumber(passport);
        if (countryOfResidence != null && !countryOfResidence.isBlank()
                && (customer.getCountryOfResidence() == null || customer.getCountryOfResidence().isBlank())) {
            customer.setCountryOfResidence(countryOfResidence.trim());
        }
        return customers.save(customer);
    }

    private Partner requirePartner(Long id) {
        return partners.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Partner was not found."));
    }

    private void applyCore(
            Partner partner,
            String legalName,
            String country,
            String contactPerson,
            String emailRaw,
            String phone,
            String registrationDetails
    ) {
        String email = Texts.required(emailRaw, "Email").trim().toLowerCase(Locale.ROOT);
        if (partners.existsByEmailIgnoreCase(email)) {
            throw new ApiException(HttpStatus.CONFLICT, "That email is already registered as a partner.");
        }
        partner.setLegalName(Texts.required(legalName, "Legal name"));
        partner.setCountry(Texts.required(country, "Country"));
        partner.setContactPerson(Texts.required(contactPerson, "Contact person"));
        partner.setEmail(email);
        partner.setPhone(Texts.required(phone, "Phone"));
        partner.setRegistrationDetails(Texts.optional(registrationDetails));
    }

    private String resolveReferralCode(String requested) {
        String code = Texts.optional(requested);
        if (code == null) {
            return generateReferralCode();
        }
        String normalized = code.trim().toUpperCase(Locale.ROOT);
        if (partners.existsByReferralCodeIgnoreCase(normalized)) {
            throw new ApiException(HttpStatus.CONFLICT, "That referral code is already in use.");
        }
        return normalized;
    }

    private String generateReferralCode() {
        for (int i = 0; i < 12; i++) {
            String candidate = "P-" + HexFormat.of().formatHex(RANDOM.generateSeed(3)).toUpperCase(Locale.ROOT);
            if (!partners.existsByReferralCodeIgnoreCase(candidate)) {
                return candidate;
            }
        }
        throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Could not allocate a referral code.");
    }

    private static PartnerStatus parseStatus(String raw, PartnerStatus fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            return PartnerStatus.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Unknown partner status.");
        }
    }

    static PartnerView toView(Partner partner) {
        PartnerLicenceStatus licenceStatus = partner.getLicenceStatus() == null
                ? PartnerLicenceStatus.NONE
                : partner.getLicenceStatus();
        boolean licenceOnFile = partner.getLicenceObjectKey() != null && !partner.getLicenceObjectKey().isBlank();
        return new PartnerView(
                partner.getId(),
                partner.getLegalName(),
                partner.getDisplayName() == null || partner.getDisplayName().isBlank()
                        ? partner.getLegalName()
                        : partner.getDisplayName(),
                partner.getBrandPrimary(),
                partner.getCountry(),
                partner.getContactPerson(),
                partner.getEmail(),
                partner.getPhone(),
                partner.getRegistrationDetails(),
                partner.getStatus().name(),
                partner.getReferralCode(),
                partner.getWholesaleRateMinor(),
                partner.getCurrency(),
                partner.isActive(),
                licenceStatus.name(),
                partner.getLicenceFileName(),
                partner.getLicenceContentType(),
                partner.getLicenceUploadedAt() == null ? null : partner.getLicenceUploadedAt().toString(),
                partner.getLicenceRejectionReason(),
                partner.getLicenceReviewedAt() == null ? null : partner.getLicenceReviewedAt().toString(),
                partner.getLicenceReviewedBy(),
                licenceOnFile,
                partner.getCreatedAt().toString(),
                partner.getUpdatedAt().toString()
        );
    }

    private void enqueuePartnerEmail(Partner partner, String templateCode) {
        ObjectNode payload = json.createObjectNode();
        payload.put("name", partner.getContactPerson() == null ? "" : partner.getContactPerson());
        payload.put("legalName", partner.getLegalName() == null ? "" : partner.getLegalName());
        payload.put("portalUrl", partnerPortalUrl());
        payload.put("referralCode", partner.getReferralCode() == null ? "" : partner.getReferralCode());
        payload.put("supportHint", supportHint());
        notifications.enqueue("EMAIL", partner.getEmail(), templateCode, payload.toString());
    }

    private String partnerPortalUrl() {
        String base = properties.ops() == null || properties.ops().publicBaseUrl() == null
                ? ""
                : properties.ops().publicBaseUrl().replaceAll("/$", "");
        if (!StringUtils.hasText(base)) {
            return "https://golyt.co.tz/#/partner";
        }
        return base + "/#/partner";
    }

    private String supportHint() {
        String phone = properties.ops() == null ? null : properties.ops().pickupPhone();
        return StringUtils.hasText(phone) ? " on " + phone.trim() : "";
    }

    private StoredFile loadLicenceFile(Partner partner) {
        if (partner.getLicenceObjectKey() == null || partner.getLicenceObjectKey().isBlank()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "No business licence is on file for this partner.");
        }
        String contentType = partner.getLicenceContentType() == null || partner.getLicenceContentType().isBlank()
                ? "application/octet-stream"
                : partner.getLicenceContentType();
        return new StoredFile(objects.get(partner.getLicenceObjectKey()), contentType);
    }

    private static String licenceExtensionFor(String contentType, String filename) {
        if (contentType.contains("pdf")) {
            return "pdf";
        }
        if (contentType.contains("png")) {
            return "png";
        }
        if (contentType.contains("jpeg") || contentType.contains("jpg")) {
            return "jpg";
        }
        if (filename != null) {
            int dot = filename.lastIndexOf('.');
            if (dot > 0 && dot < filename.length() - 1) {
                String ext = filename.substring(dot + 1).toLowerCase(Locale.ROOT);
                if (ext.equals("pdf") || ext.equals("png") || ext.equals("jpg") || ext.equals("jpeg")) {
                    return ext.equals("jpeg") ? "jpg" : ext;
                }
            }
        }
        throw new ApiException(HttpStatus.BAD_REQUEST, "Business licence must be PDF, JPEG, or PNG.");
    }

    private QuotationView toQuote(Quotation quotation) {
        return new QuotationView(
                quotation.getId(),
                "WHOLESALE",
                "Partner wholesale transfer",
                quotation.getBagCount(),
                quotation.getCurrency(),
                quotation.getAmountMinor(),
                quotation.getExpiresAt() == null ? null : quotation.getExpiresAt().toString(),
                quotation.getCreatedAt().toString()
        );
    }

    private static PaymentView toPaymentView(PaymentTransaction tx) {
        return new PaymentView(
                tx.getId(),
                tx.getProvider(),
                tx.getStatus(),
                tx.getCurrency(),
                tx.getAmountMinor(),
                tx.getExternalRef(),
                tx.getIdempotencyKey(),
                tx.getCheckoutUrl(),
                tx.getReceiptNumber(),
                tx.getBooking() == null ? null : tx.getBooking().getId(),
                tx.getBooking() == null ? null : tx.getBooking().getBookingNumber(),
                tx.getQuotation() == null ? null : tx.getQuotation().getId(),
                tx.getCustomerAccount() == null ? null : tx.getCustomerAccount().getEmail(),
                tx.getFailureReason(),
                tx.getCreatedAt().toString(),
                tx.getPaidAt() == null ? null : tx.getPaidAt().toString(),
                tx.getRefundAmountMinor(),
                tx.getRefundedAt() == null ? null : tx.getRefundedAt().toString()
        );
    }

    /** Narrow adapter so controller DTOs stay records while service stays testable. */
    public record PartnerBookingRequestAdapter(
            String travellerFullName,
            String travellerPhone,
            String travellerEmail,
            String travellerNationality,
            String travellerPassportNumber,
            Integer bagCount,
            Long quotationId,
            String internationalArrivalFlight,
            String kiaArrivalDate,
            String zanzibarTravelDate,
            String zanzibarDepartureDate,
            String zanzibarFlight,
            String tourOperator,
            String bookingReference,
            String zanzibarHotel,
            String notes,
            Integer estimatedBagCount,
            Double estimatedWeightKgPerBag,
            String countryOfResidence,
            Boolean termsAccepted,
            Boolean personalEffectsDeclared,
            String packageMode,
            Long guestFacingAmountMinor,
            String guestFacingCurrency
    ) {
        public static PartnerBookingRequestAdapter from(tz.co.chambaka.glyt.web.dto.GlytDtos.PartnerBookingRequest request) {
            return new PartnerBookingRequestAdapter(
                    request.travellerFullName(),
                    request.travellerPhone(),
                    request.travellerEmail(),
                    request.travellerNationality(),
                    request.travellerPassportNumber(),
                    request.bagCount(),
                    request.quotationId(),
                    request.internationalArrivalFlight(),
                    request.kiaArrivalDate(),
                    request.zanzibarTravelDate(),
                    request.zanzibarDepartureDate(),
                    request.zanzibarFlight(),
                    request.tourOperator(),
                    request.bookingReference(),
                    request.zanzibarHotel(),
                    request.notes(),
                    request.estimatedBagCount(),
                    request.estimatedWeightKgPerBag(),
                    request.countryOfResidence(),
                    request.termsAccepted(),
                    request.personalEffectsDeclared(),
                    request.packageMode(),
                    request.guestFacingAmountMinor(),
                    request.guestFacingCurrency()
            );
        }
    }
}
