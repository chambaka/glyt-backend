package tz.co.chambaka.glyt.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import tz.co.chambaka.glyt.domain.Booking;
import tz.co.chambaka.glyt.domain.Customer;
import tz.co.chambaka.glyt.domain.Partner;
import tz.co.chambaka.glyt.domain.Quotation;
import tz.co.chambaka.glyt.config.AppProperties;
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
import tz.co.chambaka.glyt.security.AuthUser;
import tz.co.chambaka.glyt.security.JwtService;
import tz.co.chambaka.glyt.storage.ObjectStore;
import tz.co.chambaka.glyt.support.ServiceTestData;
import tz.co.chambaka.glyt.support.TestFixtures;
import tz.co.chambaka.glyt.web.ApiException;
import tz.co.chambaka.glyt.web.dto.GlytDtos.BookingView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PartnerAssignRateRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PartnerAuthResponse;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PartnerBookingRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PartnerCreateRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PartnerLicenceRejectRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PartnerRegisterRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PartnerView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.QuotationView;
import tz.co.chambaka.glyt.service.PartnerService.PartnerBookingRequestAdapter;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PartnerServiceTest {

    private static final String GOOD_PASSWORD = "Golyt#2026Partner";

    @Mock PartnerRepository partners;
    @Mock PartnerUserRepository partnerUsers;
    @Mock PartnerPasswordResetTokenRepository resetTokens;
    @Mock BookingRepository bookings;
    @Mock CustomerRepository customers;
    @Mock QuotationRepository quotations;
    @Mock PaymentTransactionRepository payments;
    @Mock PricingSettingsService pricing;
    @Mock CustomerBookingService bookingViews;
    @Mock CodeGenerator codes;
    @Mock PasswordEncoder passwords;
    @Mock StaffContext staff;
    @Mock ObjectStore objects;
    @Mock NotificationService notifications;

    private PartnerAuthService auth;
    private PartnerService service;
    private Partner partner;
    private AppProperties properties;

    @BeforeEach
    void setUp() {
        properties = TestFixtures.appProperties();
        JwtService jwt = new JwtService(properties);
        auth = new PartnerAuthService(
                partners,
                partnerUsers,
                resetTokens,
                passwords,
                jwt,
                properties,
                mock(NotificationService.class)
        );
        service = new PartnerService(
                partners, partnerUsers, resetTokens, bookings, customers, quotations, payments, pricing, auth,
                bookingViews, codes, passwords, staff, objects, notifications, properties, new ObjectMapper()
        );
        when(pricing.require()).thenReturn(TestFixtures.pricingSettings());
        when(passwords.encode(anyString())).thenReturn("ENCODED");
        when(passwords.matches(GOOD_PASSWORD, "ENCODED")).thenReturn(true);
        when(partners.save(any(Partner.class))).thenAnswer(invocation -> {
            Partner row = invocation.getArgument(0);
            if (row.getId() == null) {
                row.setId(9L);
            }
            return row;
        });
        when(codes.next("booking", "BK-", 6)).thenReturn("BK-000100");
        when(codes.next("customer", "CU-", 6)).thenReturn("CU-000100");

        when(quotations.save(any(Quotation.class))).thenAnswer(ServiceTestData.assignId(40L));
        when(bookings.save(any(Booking.class))).thenAnswer(ServiceTestData.assignId(50L));
        when(customers.save(any(Customer.class))).thenAnswer(ServiceTestData.assignId(60L));
        when(customers.findByPassportNumberIgnoreCaseAndNationalityIgnoreCase(anyString(), anyString()))
                .thenReturn(Optional.empty());

        partner = activatedPartner(9L);
        when(partners.findById(9L)).thenReturn(Optional.of(partner));
        when(partners.findByEmailIgnoreCase("partner@golyt.co.tz")).thenReturn(Optional.of(partner));
        UserAccount admin = new UserAccount();
        admin.setFullName("Admin Desk");
        when(staff.account()).thenReturn(admin);
    }

    @AfterEach
    void tearDown() {
        ServiceTestData.clearAuth();
    }

    private static Partner activatedPartner(long id) {
        Partner row = basePartner(id);
        row.setStatus(PartnerStatus.ACTIVATED);
        row.setLicenceStatus(PartnerLicenceStatus.APPROVED);
        return row;
    }

    private static Partner approvedPartner(long id) {
        Partner row = basePartner(id);
        row.setStatus(PartnerStatus.APPROVED);
        row.setLicenceStatus(PartnerLicenceStatus.NONE);
        return row;
    }

    private static Partner basePartner(long id) {
        Partner row = new Partner();
        row.setId(id);
        row.setLegalName("Demo Partner Ltd");
        row.setCountry("TZ");
        row.setContactPerson("Partner Desk");
        row.setEmail("partner@golyt.co.tz");
        row.setPhone("+255700000010");
        row.setReferralCode("GOLYT-REF");
        row.setWholesaleRateMinor(7565L);
        row.setCurrency("USD");
        row.setPasswordHash("ENCODED");
        row.setActive(true);
        return row;
    }

    private static void api(Runnable action, HttpStatus status, String message) {
        ApiException ex = ServiceTestData.expectApi(action);
        assertThat(ex.status()).isEqualTo(status);
        assertThat(ex.getMessage()).contains(message);
    }

    private PartnerBookingRequestAdapter bookingRequest(Boolean terms, Boolean personalEffects) {
        return new PartnerBookingRequestAdapter(
                "Traveller One",
                "+255711000111",
                "traveller@example.com",
                "TZ",
                "P1234567",
                2,
                null,
                "KQ 100",
                "2026-06-01",
                "2026-06-02",
                "2026-06-10",
                "PW 200",
                null,
                null,
                "Hotel Z",
                null,
                2,
                20.0,
                "TZ",
                terms,
                personalEffects,
                null,
                null,
                null
        );
    }

    @Test
    void listAndGetRequireAdmin() {
        when(partners.findAll()).thenReturn(List.of(partner));
        List<PartnerView> rows = service.list();
        assertThat(rows).hasSize(1);
        assertThat(service.get(9L).email()).isEqualTo("partner@golyt.co.tz");
        verify(staff, org.mockito.Mockito.atLeastOnce()).require(Role.ADMIN);

        when(partners.findById(99L)).thenReturn(Optional.empty());
        api(() -> service.get(99L), HttpStatus.NOT_FOUND, "Partner was not found");
    }

    @Test
    void createPartnerWithCustomReferralRateAndStatus() {
        when(partners.existsByEmailIgnoreCase("new@example.co.tz")).thenReturn(false);
        when(partners.existsByReferralCodeIgnoreCase("CUSTOM-REF")).thenReturn(false);

        PartnerView view = service.create(new PartnerCreateRequest(
                "New Partner", "KE", "Desk", "new@example.co.tz", "+255711000222",
                "Reg", "Secure#Pass99!!", "custom-ref", 5000L, "usd", "PENDING"));

        assertThat(view.status()).isEqualTo("PENDING");
        assertThat(view.referralCode()).isEqualTo("CUSTOM-REF");
        assertThat(view.wholesaleRateMinor()).isEqualTo(5000L);
        assertThat(view.currency()).isEqualTo("USD");
        assertThat(view.active()).isTrue();
    }

    @Test
    void createPartnerGeneratesReferralAndRejectsConflicts() {
        when(partners.existsByEmailIgnoreCase("dup@golyt.co.tz")).thenReturn(true);
        api(() -> service.create(new PartnerCreateRequest(
                "Dup", "TZ", "Desk", "dup@golyt.co.tz", "+255711000222",
                null, "Secure#Pass99!!", null, null, null, null)), HttpStatus.CONFLICT, "already registered");

        when(partners.existsByEmailIgnoreCase("ok@example.co.tz")).thenReturn(false);
        when(partners.existsByReferralCodeIgnoreCase("TAKEN")).thenReturn(true);
        api(() -> service.create(new PartnerCreateRequest(
                "Ok Co", "TZ", "Desk", "ok@example.co.tz", "+255711000223",
                null, "Secure#Pass99!!", "taken", null, null, null)), HttpStatus.CONFLICT, "referral code");

        when(partners.existsByReferralCodeIgnoreCase(anyString())).thenReturn(false);
        api(() -> service.create(new PartnerCreateRequest(
                "Bad rate", "TZ", "Desk", "ok@example.co.tz", "+255711000223",
                null, "Secure#Pass99!!", null, 0L, null, null)), HttpStatus.BAD_REQUEST, "Wholesale rate must be positive");

        api(() -> service.create(new PartnerCreateRequest(
                "Bad status", "TZ", "Desk", "ok@example.co.tz", "+255711000223",
                null, "Secure#Pass99!!", null, null, null, "NOPE")), HttpStatus.BAD_REQUEST, "Unknown partner status");

        PartnerView disabled = service.create(new PartnerCreateRequest(
                "Disabled Co", "TZ", "Desk", "ok@example.co.tz", "+255711000223",
                null, "Secure#Pass99!!", null, null, null, "DISABLED"));
        assertThat(disabled.status()).isEqualTo("DISABLED");
        assertThat(disabled.active()).isFalse();
        assertThat(disabled.referralCode()).startsWith("P-");
    }

    @Test
    void registerCreatesPendingPartner() {
        when(partners.existsByEmailIgnoreCase("self@example.co.tz")).thenReturn(false);
        when(partners.existsByReferralCodeIgnoreCase(anyString())).thenReturn(false);

        PartnerView view = service.register(new PartnerRegisterRequest(
                "Self Serve", "TZ", "Desk", "self@example.co.tz", "+255711000333", "details", "Secure#Pass99!!"));

        assertThat(view.status()).isEqualTo("PENDING");
        assertThat(view.active()).isTrue();
        assertThat(view.referralCode()).startsWith("P-");
        verify(staff, never()).require(any());
        verify(notifications).enqueue(
                org.mockito.ArgumentMatchers.eq("EMAIL"),
                org.mockito.ArgumentMatchers.eq("self@example.co.tz"),
                org.mockito.ArgumentMatchers.eq("PARTNER_WELCOME"),
                org.mockito.ArgumentMatchers.contains("Self Serve")
        );
    }

    @Test
    void createDoesNotSendWelcomeEmail() {
        when(partners.existsByEmailIgnoreCase("new@example.co.tz")).thenReturn(false);
        when(partners.existsByReferralCodeIgnoreCase(anyString())).thenReturn(false);

        service.create(new PartnerCreateRequest(
                "New Partner", "KE", "Desk", "new@example.co.tz", "+255711000222",
                "Reg", "Secure#Pass99!!", null, null, null, null));

        verify(notifications, never()).enqueue(anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void approveMarksApprovedWithoutPartnerWholesaleRate() {
        Partner pending = approvedPartner(9L);
        pending.setStatus(PartnerStatus.PENDING);
        pending.setWholesaleRateMinor(null);
        when(partners.findById(9L)).thenReturn(Optional.of(pending));

        PartnerView view = service.approve(9L);
        assertThat(view.status()).isEqualTo("APPROVED");
        assertThat(pending.isActive()).isTrue();
        verify(staff, org.mockito.Mockito.atLeastOnce()).require(Role.ADMIN);
    }

    @Test
    void loginIssuesPartnerJwtForApprovedOrActivatedPartner() {
        PartnerAuthResponse response = auth.login("partner@golyt.co.tz", GOOD_PASSWORD);
        assertThat(response.token()).isNotBlank();
        assertThat(response.partner().email()).isEqualTo("partner@golyt.co.tz");
        assertThat(response.partner().referralCode()).isEqualTo("GOLYT-REF");

        partner.setStatus(PartnerStatus.APPROVED);
        assertThat(auth.login("partner@golyt.co.tz", GOOD_PASSWORD).partner().status()).isEqualTo("APPROVED");

        partner.setStatus(PartnerStatus.PENDING);
        api(() -> auth.login("partner@golyt.co.tz", GOOD_PASSWORD), HttpStatus.FORBIDDEN, "awaiting approval");
    }

    @Test
    void loginRejectsUnknownDisabledAndBadPassword() {
        when(partners.findByEmailIgnoreCase("missing@golyt.co.tz")).thenReturn(Optional.empty());
        api(() -> auth.login("missing@golyt.co.tz", GOOD_PASSWORD), HttpStatus.UNAUTHORIZED, "not correct");

        partner.setActive(false);
        api(() -> auth.login("partner@golyt.co.tz", GOOD_PASSWORD), HttpStatus.FORBIDDEN, "disabled");

        partner.setActive(true);
        partner.setStatus(PartnerStatus.DISABLED);
        api(() -> auth.login("partner@golyt.co.tz", GOOD_PASSWORD), HttpStatus.FORBIDDEN, "disabled");

        partner.setStatus(PartnerStatus.ACTIVATED);
        when(passwords.matches("bad", "ENCODED")).thenReturn(false);
        api(() -> auth.login("partner@golyt.co.tz", "bad"), HttpStatus.UNAUTHORIZED, "not correct");
    }

    @Test
    void meAndRequirePartnerValidatePrincipal() {
        ServiceTestData.authenticate(new AuthUser(9L, "partner@golyt.co.tz", "Demo Partner Ltd", Role.PARTNER, null, 0, false));
        assertThat(auth.me().email()).isEqualTo("partner@golyt.co.tz");

        ServiceTestData.authenticate(new AuthUser(1L, "staff@golyt.co.tz", "Staff", Role.ADMIN, "KIA", 0, false));
        api(auth::me, HttpStatus.FORBIDDEN, "Partner sign-in is required");

        ServiceTestData.authenticate(new AuthUser(99L, "gone@golyt.co.tz", "Gone", Role.PARTNER, null, 0, false));
        when(partners.findById(99L)).thenReturn(Optional.empty());
        api(auth::me, HttpStatus.UNAUTHORIZED, "Sign in to continue");

        ServiceTestData.authenticate(new AuthUser(9L, "partner@golyt.co.tz", "Demo Partner Ltd", Role.PARTNER, null, 0, false));
        partner.setStatus(PartnerStatus.PENDING);
        api(auth::me, HttpStatus.FORBIDDEN, "not active");
    }

    @Test
    void createBookingUsesWholesaleRateAndIsolatesPartnerBookings() {
        ServiceTestData.authenticate(new AuthUser(9L, "partner@golyt.co.tz", "Demo Partner Ltd", Role.PARTNER, null, 0, false));
        BookingView expected = org.mockito.Mockito.mock(BookingView.class);
        when(bookingViews.getBooking(50L)).thenReturn(expected);

        BookingView created = service.createBooking(bookingRequest(true, true));
        assertThat(created).isSameAs(expected);

        ArgumentCaptor<Quotation> quote = ArgumentCaptor.forClass(Quotation.class);
        verify(quotations).save(quote.capture());
        assertThat(quote.getValue().getAmountMinor()).isEqualTo(15_130L);
        assertThat(quote.getValue().getCurrency()).isEqualTo("USD");
        assertThat(quote.getValue().getPayloadJson()).contains("\"rateLabel\":\"WHOLESALE\"");

        ArgumentCaptor<Booking> booking = ArgumentCaptor.forClass(Booking.class);
        verify(bookings).save(booking.capture());
        assertThat(booking.getValue().getChannel()).isEqualTo("PARTNER");
        assertThat(booking.getValue().getPartner().getId()).isEqualTo(9L);
        assertThat(booking.getValue().getStatus()).isEqualTo("PENDING_PAYMENT");

        Booking own = booking.getValue();
        own.setId(50L);
        Booking foreign = ServiceTestData.booking(99L, ServiceTestData.customer(2L));
        Partner other = activatedPartner(8L);
        foreign.setPartner(other);
        when(bookings.findByPartnerIdOrderByCreatedAtDesc(9L)).thenReturn(List.of(own));
        when(bookingViews.getBooking(50L)).thenReturn(expected);

        List<BookingView> mine = service.myBookings();
        assertThat(mine).containsExactly(expected);
        verify(bookings).findByPartnerIdOrderByCreatedAtDesc(9L);
        verify(bookingViews, never()).getBooking(99L);
    }

    @Test
    void createBookingValidatesTermsAndQuotation() {
        ServiceTestData.authenticate(new AuthUser(9L, "partner@golyt.co.tz", "Demo Partner Ltd", Role.PARTNER, null, 0, false));

        api(() -> service.createBooking(bookingRequest(false, true)), HttpStatus.BAD_REQUEST, "accept the terms");
        api(() -> service.createBooking(bookingRequest(true, false)), HttpStatus.BAD_REQUEST, "personal effects");

        Quotation expired = new Quotation();
        expired.setId(40L);
        expired.setCurrency("USD");
        expired.setAmountMinor(7000L);
        expired.setBagCount(1);
        expired.setExpiresAt(Instant.now().minus(1, ChronoUnit.HOURS));
        when(quotations.findById(40L)).thenReturn(Optional.of(expired));
        PartnerBookingRequestAdapter withQuote = new PartnerBookingRequestAdapter(
                "Traveller One", "+255711000111", "traveller@example.com", "TZ", "P1234567",
                1, 40L, "KQ 100", "2026-06-01", "2026-06-02", "2026-06-10",
                "PW 200", null, null, "Hotel Z", null, 1, 20.0, "TZ", true, true,
                null, null, null);
        api(() -> service.createBooking(withQuote), HttpStatus.BAD_REQUEST, "Quotation has expired");

        when(quotations.findById(41L)).thenReturn(Optional.empty());
        PartnerBookingRequestAdapter missingQuote = new PartnerBookingRequestAdapter(
                "Traveller One", "+255711000111", "traveller@example.com", "TZ", "P1234567",
                1, 41L, "KQ 100", "2026-06-01", "2026-06-02", "2026-06-10",
                "PW 200", null, null, "Hotel Z", null, 1, 20.0, "TZ", true, true,
                null, null, null);
        api(() -> service.createBooking(missingQuote), HttpStatus.NOT_FOUND, "Quotation was not found");
    }

    @Test
    void createBookingReusesExistingCustomerAndDefaultBagCount() {
        ServiceTestData.authenticate(new AuthUser(9L, "partner@golyt.co.tz", "Demo Partner Ltd", Role.PARTNER, null, 0, false));
        Customer existing = ServiceTestData.customer(60L);
        existing.setCountryOfResidence(null);
        when(customers.findByPassportNumberIgnoreCaseAndNationalityIgnoreCase("P1234567", "TZ"))
                .thenReturn(Optional.of(existing));
        BookingView expected = org.mockito.Mockito.mock(BookingView.class);
        when(bookingViews.getBooking(50L)).thenReturn(expected);

        PartnerBookingRequestAdapter request = new PartnerBookingRequestAdapter(
                "Traveller One", "+255711000111", "traveller@example.com", "tz", "p1234567",
                null, null, "KQ 100", "2026-06-01", "2026-06-02", "2026-06-10",
                null, "Tour Co", "REF-1", "Hotel Z", "note", null, null, "KE", true, true,
                "INCLUDED", 9900L, "USD");

        assertThat(service.createBooking(request)).isSameAs(expected);
        assertThat(existing.getCountryOfResidence()).isEqualTo("KE");
        ArgumentCaptor<Quotation> quote = ArgumentCaptor.forClass(Quotation.class);
        verify(quotations).save(quote.capture());
        assertThat(quote.getValue().getBagCount()).isEqualTo(1);
        ArgumentCaptor<Booking> booking = ArgumentCaptor.forClass(Booking.class);
        verify(bookings).save(booking.capture());
        assertThat(booking.getValue().getPackageMode()).isEqualTo("INCLUDED");
        assertThat(booking.getValue().getGuestFacingAmountMinor()).isEqualTo(9900L);
        assertThat(booking.getValue().getGuestFacingCurrency()).isEqualTo("USD");
    }

    @Test
    void createWholesaleQuoteValidatesAndMapsView() {
        ServiceTestData.authenticate(new AuthUser(9L, "partner@golyt.co.tz", "Demo Partner Ltd", Role.PARTNER, null, 0, false));
        QuotationView view = service.createWholesaleQuote(partner, 3);
        assertThat(view.totalAmountMinor()).isEqualTo(22_695L);
        assertThat(view.productCode()).isEqualTo("WHOLESALE");
        assertThat(view.productName()).isEqualTo("Partner wholesale transfer");

        var unconfigured = TestFixtures.pricingSettings();
        unconfigured.setWholesaleAmountMinor(0L);
        when(pricing.require()).thenReturn(unconfigured);
        partner.setWholesaleRateMinor(null);
        api(() -> service.createWholesaleQuote(partner, 1), HttpStatus.BAD_REQUEST, "Business Partner pricing is not configured");
        partner.setWholesaleRateMinor(7565L);
        when(pricing.require()).thenReturn(TestFixtures.pricingSettings());
        api(() -> service.createWholesaleQuote(partner, 0), HttpStatus.BAD_REQUEST, "bagCount must be at least 1");
    }

    @Test
    void assignRateAndDisable() {
        PartnerView rate = service.assignRate(9L, new PartnerAssignRateRequest(6500L, "usd"));
        assertThat(rate.wholesaleRateMinor()).isEqualTo(6500L);
        assertThat(rate.currency()).isEqualTo("USD");

        api(() -> service.assignRate(9L, new PartnerAssignRateRequest(0L, "USD")),
                HttpStatus.BAD_REQUEST, "positive amount");

        PartnerView disabled = service.disable(9L);
        assertThat(disabled.status()).isEqualTo("DISABLED");
        assertThat(disabled.active()).isFalse();
        assertThat(partner.getTokenVersion()).isEqualTo(1);
    }

    @Test
    void deleteRemovesPartnerWithoutBookings() {
        when(bookings.countByPartnerId(9L)).thenReturn(0L);
        service.delete(9L);
        verify(resetTokens).deleteByPartnerId(9L);
        verify(partnerUsers).deleteByPartnerId(9L);
        verify(partners).delete(partner);
    }

    @Test
    void deleteBlockedWhenPartnerHasBookings() {
        when(bookings.countByPartnerId(9L)).thenReturn(2L);
        api(() -> service.delete(9L), HttpStatus.CONFLICT, "Disable instead");
        verify(partners, never()).delete(any(Partner.class));
    }

    @Test
    void resolveReferralCodeOnlyForActivatedPartners() {
        when(partners.findByReferralCodeIgnoreCase(anyString())).thenReturn(Optional.of(partner));
        assertThat(service.resolveReferralCodeIfKnown(" golyt-ref ")).isEqualTo("GOLYT-REF");

        partner.setStatus(PartnerStatus.APPROVED);
        assertThat(service.resolveReferralCodeIfKnown("GOLYT-REF")).isNull();

        partner.setStatus(PartnerStatus.DISABLED);
        assertThat(service.resolveReferralCodeIfKnown("GOLYT-REF")).isNull();
        when(partners.findByReferralCodeIgnoreCase(anyString())).thenReturn(Optional.empty());
        assertThat(service.resolveReferralCodeIfKnown("UNKNOWN")).isNull();
        assertThat(service.resolveReferralCodeIfKnown("  ")).isNull();
        assertThat(service.resolveReferralCodeIfKnown(null)).isNull();
    }

    @Test
    void bookingRequiresActivatedPartner() {
        ServiceTestData.authenticate(new AuthUser(9L, "partner@golyt.co.tz", "Demo Partner Ltd", Role.PARTNER, null, 0, false));
        partner.setStatus(PartnerStatus.APPROVED);
        api(() -> service.createBooking(bookingRequest(true, true)), HttpStatus.FORBIDDEN, "business licence");
    }

    @Test
    void approveAndRejectLicence() {
        Partner pendingLicence = approvedPartner(9L);
        pendingLicence.setLicenceObjectKey("partners/9/licence.pdf");
        pendingLicence.setLicenceFileName("licence.pdf");
        pendingLicence.setLicenceStatus(PartnerLicenceStatus.SUBMITTED);
        when(partners.findById(9L)).thenReturn(Optional.of(pendingLicence));

        PartnerView activated = service.approveLicence(9L);
        assertThat(activated.status()).isEqualTo("ACTIVATED");
        assertThat(activated.licenceStatus()).isEqualTo("APPROVED");
        assertThat(pendingLicence.getLicenceReviewedBy()).isEqualTo("Admin Desk");
        verify(notifications).enqueue(
                org.mockito.ArgumentMatchers.eq("EMAIL"),
                org.mockito.ArgumentMatchers.eq("partner@golyt.co.tz"),
                org.mockito.ArgumentMatchers.eq("PARTNER_ACTIVATED"),
                org.mockito.ArgumentMatchers.contains("GOLYT-REF")
        );

        Partner rejected = approvedPartner(9L);
        rejected.setLicenceObjectKey("partners/9/licence.pdf");
        rejected.setLicenceStatus(PartnerLicenceStatus.SUBMITTED);
        when(partners.findById(9L)).thenReturn(Optional.of(rejected));
        PartnerView view = service.rejectLicence(9L, new PartnerLicenceRejectRequest("Blurry scan"));
        assertThat(view.status()).isEqualTo("APPROVED");
        assertThat(view.licenceStatus()).isEqualTo("REJECTED");
        assertThat(view.licenceRejectionReason()).isEqualTo("Blurry scan");
    }

    @Test
    void partnerBookingRequestAdapterFromMapsAllFields() {
        PartnerBookingRequest dto = new PartnerBookingRequest(
                "Name", "+2557", "a@b.c", "TZ", "P1", 3, 40L,
                "KQ 1", "2026-01-01", "2026-01-02", "2026-01-10", "PW 1",
                "Tour", "REF", "Hotel", "notes", 4, 12.5, "KE", true, false,
                "OPTIONAL_UPGRADE", 12000L, "EUR");
        PartnerBookingRequestAdapter adapter = PartnerBookingRequestAdapter.from(dto);
        assertThat(adapter.travellerFullName()).isEqualTo("Name");
        assertThat(adapter.bagCount()).isEqualTo(3);
        assertThat(adapter.quotationId()).isEqualTo(40L);
        assertThat(adapter.estimatedBagCount()).isEqualTo(4);
        assertThat(adapter.estimatedWeightKgPerBag()).isEqualTo(12.5);
        assertThat(adapter.termsAccepted()).isTrue();
        assertThat(adapter.personalEffectsDeclared()).isFalse();
        assertThat(adapter.zanzibarHotel()).isEqualTo("Hotel");
        assertThat(adapter.countryOfResidence()).isEqualTo("KE");
        assertThat(adapter.packageMode()).isEqualTo("OPTIONAL_UPGRADE");
        assertThat(adapter.guestFacingAmountMinor()).isEqualTo(12000L);
        assertThat(adapter.guestFacingCurrency()).isEqualTo("EUR");
    }

    @Test
    void wholesaleQuoteUsesPlatformPricingCurrency() {
        var settings = TestFixtures.pricingSettings();
        settings.setCurrency("USD");
        when(pricing.require()).thenReturn(settings);
        QuotationView view = service.createWholesaleQuote(partner, 1);
        assertThat(view.currency()).isEqualTo("USD");
        assertThat(view.totalAmountMinor()).isEqualTo(7565L);
    }
}
