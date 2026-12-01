package tz.co.chambaka.glyt.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tz.co.chambaka.glyt.domain.Booking;
import tz.co.chambaka.glyt.domain.Customer;
import tz.co.chambaka.glyt.domain.Partner;
import tz.co.chambaka.glyt.domain.Quotation;
import tz.co.chambaka.glyt.domain.ServiceCatalogItem;
import tz.co.chambaka.glyt.domain.enums.PartnerStatus;
import tz.co.chambaka.glyt.domain.enums.Role;
import tz.co.chambaka.glyt.repo.BookingRepository;
import tz.co.chambaka.glyt.repo.CustomerRepository;
import tz.co.chambaka.glyt.repo.PartnerRepository;
import tz.co.chambaka.glyt.repo.QuotationRepository;
import tz.co.chambaka.glyt.repo.ServiceCatalogRepository;
import tz.co.chambaka.glyt.web.ApiException;
import tz.co.chambaka.glyt.web.dto.GlytDtos.BookingView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PartnerAssignRateRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PartnerCreateRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PartnerRegisterRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PartnerView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.QuotationView;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class PartnerService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final PartnerRepository partners;
    private final BookingRepository bookings;
    private final CustomerRepository customers;
    private final QuotationRepository quotations;
    private final ServiceCatalogRepository services;
    private final PartnerAuthService auth;
    private final CustomerBookingService bookingViews;
    private final CodeGenerator codes;
    private final PasswordEncoder passwords;
    private final StaffContext staff;
    private final ObjectMapper json;

    public PartnerService(
            PartnerRepository partners,
            BookingRepository bookings,
            CustomerRepository customers,
            QuotationRepository quotations,
            ServiceCatalogRepository services,
            PartnerAuthService auth,
            CustomerBookingService bookingViews,
            CodeGenerator codes,
            PasswordEncoder passwords,
            StaffContext staff,
            ObjectMapper json
    ) {
        this.partners = partners;
        this.bookings = bookings;
        this.customers = customers;
        this.quotations = quotations;
        this.services = services;
        this.auth = auth;
        this.bookingViews = bookingViews;
        this.codes = codes;
        this.passwords = passwords;
        this.staff = staff;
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
        PartnerStatus status = parseStatus(request.status(), PartnerStatus.APPROVED);
        partner.setStatus(status);
        partner.setActive(status != PartnerStatus.DISABLED);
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
        partner.setActive(true);
        partners.save(partner);
        return toView(partner);
    }

    @Transactional
    public PartnerView approve(Long id) {
        staff.require(Role.ADMIN);
        Partner partner = requirePartner(id);
        if (partner.getWholesaleRateMinor() == null || partner.getWholesaleRateMinor() <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Assign a wholesale rate before approving the partner.");
        }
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

    @Transactional(readOnly = true)
    public List<BookingView> myBookings() {
        Partner partner = auth.requirePartner();
        return bookings.findByPartnerIdOrderByCreatedAtDesc(partner.getId()).stream()
                .map(booking -> bookingViews.getBooking(booking.getId()))
                .toList();
    }

    @Transactional
    public QuotationView createWholesaleQuote(Partner partner, Long serviceId, int bagCount) {
        return toQuote(buildWholesaleQuote(partner, serviceId, bagCount));
    }

    private Quotation buildWholesaleQuote(Partner partner, Long serviceId, int bagCount) {
        if (partner.getWholesaleRateMinor() == null || partner.getWholesaleRateMinor() <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Wholesale rate is not assigned for this partner.");
        }
        if (bagCount < 1) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "bagCount must be at least 1.");
        }
        ServiceCatalogItem item = resolveService(serviceId);
        long unit = partner.getWholesaleRateMinor();
        long total = unit * bagCount;
        Quotation quotation = new Quotation();
        quotation.setService(item);
        quotation.setCurrency(partner.getCurrency() == null || partner.getCurrency().isBlank() ? "USD" : partner.getCurrency());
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
            payload.put("totalAmountMinor", total);
            payload.put("rateLabel", "WHOLESALE");
            payload.put("partnerId", partner.getId());
            payload.put("createdAt", createdAt.toString());
            payload.put("serviceCode", item.getCode());
            quotation.setPayloadJson(json.writeValueAsString(payload));
        } catch (Exception ex) {
            quotation.setPayloadJson(null);
        }
        return quotations.save(quotation);
    }

    @Transactional
    public BookingView createBooking(PartnerBookingRequestAdapter request) {
        Partner partner = auth.requirePartner();
        if (partner.getWholesaleRateMinor() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Wholesale rate is not assigned for this partner.");
        }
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
            quotation = buildWholesaleQuote(partner, request.serviceId(), bags);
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
        bookings.save(booking);
        return bookingViews.getBooking(booking.getId());
    }

    @Transactional(readOnly = true)
    public String resolveReferralCodeIfKnown(String raw) {
        String code = Texts.optional(raw);
        if (code == null) {
            return null;
        }
        return partners.findByReferralCodeIgnoreCase(code.trim())
                .filter(partner -> partner.getStatus() == PartnerStatus.APPROVED && partner.isActive())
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

    private ServiceCatalogItem resolveService(Long serviceId) {
        if (serviceId != null) {
            return services.findById(serviceId)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Service was not found."));
        }
        return services.findAll().stream()
                .filter(ServiceCatalogItem::isActive)
                .findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "No active service catalog item is configured."));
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
        return new PartnerView(
                partner.getId(),
                partner.getLegalName(),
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
                partner.getCreatedAt().toString(),
                partner.getUpdatedAt().toString()
        );
    }

    private QuotationView toQuote(Quotation quotation) {
        return new QuotationView(
                quotation.getId(),
                quotation.getService().getId(),
                quotation.getService().getCode(),
                quotation.getService().getName(),
                quotation.getBagCount(),
                quotation.getCurrency(),
                quotation.getAmountMinor(),
                quotation.getExpiresAt() == null ? null : quotation.getExpiresAt().toString(),
                quotation.getCreatedAt().toString()
        );
    }

    /** Narrow adapter so controller DTOs stay records while service stays testable. */
    public record PartnerBookingRequestAdapter(
            String travellerFullName,
            String travellerPhone,
            String travellerEmail,
            String travellerNationality,
            String travellerPassportNumber,
            Long serviceId,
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
            Boolean personalEffectsDeclared
    ) {
        public static PartnerBookingRequestAdapter from(tz.co.chambaka.glyt.web.dto.GlytDtos.PartnerBookingRequest request) {
            return new PartnerBookingRequestAdapter(
                    request.travellerFullName(),
                    request.travellerPhone(),
                    request.travellerEmail(),
                    request.travellerNationality(),
                    request.travellerPassportNumber(),
                    request.serviceId(),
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
                    request.personalEffectsDeclared()
            );
        }
    }
}
