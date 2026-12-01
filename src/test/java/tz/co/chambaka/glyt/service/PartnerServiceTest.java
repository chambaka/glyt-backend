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
import tz.co.chambaka.glyt.domain.ServiceCatalogItem;
import tz.co.chambaka.glyt.domain.enums.PartnerStatus;
import tz.co.chambaka.glyt.domain.enums.Role;
import tz.co.chambaka.glyt.repo.BookingRepository;
import tz.co.chambaka.glyt.repo.CustomerRepository;
import tz.co.chambaka.glyt.repo.PartnerRepository;
import tz.co.chambaka.glyt.repo.QuotationRepository;
import tz.co.chambaka.glyt.repo.ServiceCatalogRepository;
import tz.co.chambaka.glyt.security.AuthUser;
import tz.co.chambaka.glyt.security.JwtService;
import tz.co.chambaka.glyt.support.ServiceTestData;
import tz.co.chambaka.glyt.support.TestFixtures;
import tz.co.chambaka.glyt.web.ApiException;
import tz.co.chambaka.glyt.web.dto.GlytDtos.BookingView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PartnerAssignRateRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PartnerAuthResponse;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PartnerView;
import tz.co.chambaka.glyt.service.PartnerService.PartnerBookingRequestAdapter;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PartnerServiceTest {

    private static final String GOOD_PASSWORD = "Golyt#2026Partner";

    @Mock PartnerRepository partners;
    @Mock BookingRepository bookings;
    @Mock CustomerRepository customers;
    @Mock QuotationRepository quotations;
    @Mock ServiceCatalogRepository services;
    @Mock CustomerBookingService bookingViews;
    @Mock CodeGenerator codes;
    @Mock PasswordEncoder passwords;
    @Mock StaffContext staff;

    private PartnerAuthService auth;
    private PartnerService service;
    private Partner partner;
    private ServiceCatalogItem catalogItem;

    @BeforeEach
    void setUp() {
        JwtService jwt = new JwtService(TestFixtures.appProperties());
        auth = new PartnerAuthService(partners, passwords, jwt);
        service = new PartnerService(
                partners, bookings, customers, quotations, services, auth, bookingViews, codes, passwords, staff, new ObjectMapper()
        );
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

        catalogItem = new ServiceCatalogItem();
        catalogItem.setId(2L);
        catalogItem.setCode("RETAIL");
        catalogItem.setName("Retail");
        catalogItem.setActive(true);
        when(services.findById(2L)).thenReturn(Optional.of(catalogItem));
        when(services.findAll()).thenReturn(List.of(catalogItem));
        when(quotations.save(any(Quotation.class))).thenAnswer(ServiceTestData.assignId(40L));
        when(bookings.save(any(Booking.class))).thenAnswer(ServiceTestData.assignId(50L));
        when(customers.save(any(Customer.class))).thenAnswer(ServiceTestData.assignId(60L));
        when(customers.findByPassportNumberIgnoreCaseAndNationalityIgnoreCase(anyString(), anyString()))
                .thenReturn(Optional.empty());

        partner = approvedPartner(9L);
        when(partners.findById(9L)).thenReturn(Optional.of(partner));
        when(partners.findByEmailIgnoreCase("partner@golyt.co.tz")).thenReturn(Optional.of(partner));
    }

    @AfterEach
    void tearDown() {
        ServiceTestData.clearAuth();
    }

    private static Partner approvedPartner(long id) {
        Partner row = new Partner();
        row.setId(id);
        row.setLegalName("Demo Partner Ltd");
        row.setCountry("TZ");
        row.setContactPerson("Partner Desk");
        row.setEmail("partner@golyt.co.tz");
        row.setPhone("+255700000010");
        row.setStatus(PartnerStatus.APPROVED);
        row.setReferralCode("GOLYT-REF");
        row.setWholesaleRateMinor(7000L);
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

    @Test
    void approveRequiresWholesaleRateThenMarksApproved() {
        Partner pending = approvedPartner(9L);
        pending.setStatus(PartnerStatus.PENDING);
        pending.setWholesaleRateMinor(null);
        when(partners.findById(9L)).thenReturn(Optional.of(pending));

        api(() -> service.approve(9L), HttpStatus.BAD_REQUEST, "Assign a wholesale rate");

        pending.setWholesaleRateMinor(7000L);
        PartnerView view = service.approve(9L);
        assertThat(view.status()).isEqualTo("APPROVED");
        assertThat(pending.isActive()).isTrue();
        verify(staff, org.mockito.Mockito.atLeastOnce()).require(Role.ADMIN);
    }

    @Test
    void loginIssuesPartnerJwtForApprovedPartner() {
        PartnerAuthResponse response = auth.login("partner@golyt.co.tz", GOOD_PASSWORD);
        assertThat(response.token()).isNotBlank();
        assertThat(response.partner().email()).isEqualTo("partner@golyt.co.tz");
        assertThat(response.partner().referralCode()).isEqualTo("GOLYT-REF");

        partner.setStatus(PartnerStatus.PENDING);
        api(() -> auth.login("partner@golyt.co.tz", GOOD_PASSWORD), HttpStatus.FORBIDDEN, "awaiting approval");
    }

    @Test
    void createBookingUsesWholesaleRateAndIsolatesPartnerBookings() {
        ServiceTestData.authenticate(new AuthUser(9L, "partner@golyt.co.tz", "Demo Partner Ltd", Role.PARTNER, null, 0, false));
        BookingView expected = org.mockito.Mockito.mock(BookingView.class);
        when(bookingViews.getBooking(50L)).thenReturn(expected);

        PartnerBookingRequestAdapter request = new PartnerBookingRequestAdapter(
                "Traveller One",
                "+255711000111",
                "traveller@example.com",
                "TZ",
                "P1234567",
                2L,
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
                true,
                true
        );

        BookingView created = service.createBooking(request);
        assertThat(created).isSameAs(expected);

        ArgumentCaptor<Quotation> quote = ArgumentCaptor.forClass(Quotation.class);
        verify(quotations).save(quote.capture());
        assertThat(quote.getValue().getAmountMinor()).isEqualTo(14_000L);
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
        Partner other = approvedPartner(8L);
        foreign.setPartner(other);
        when(bookings.findByPartnerIdOrderByCreatedAtDesc(9L)).thenReturn(List.of(own));
        when(bookingViews.getBooking(50L)).thenReturn(expected);

        List<BookingView> mine = service.myBookings();
        assertThat(mine).containsExactly(expected);
        verify(bookings).findByPartnerIdOrderByCreatedAtDesc(9L);
        verify(bookingViews, never()).getBooking(99L);
    }

    @Test
    void assignRateAndDisable() {
        PartnerView rate = service.assignRate(9L, new PartnerAssignRateRequest(6500L, "usd"));
        assertThat(rate.wholesaleRateMinor()).isEqualTo(6500L);
        assertThat(rate.currency()).isEqualTo("USD");

        PartnerView disabled = service.disable(9L);
        assertThat(disabled.status()).isEqualTo("DISABLED");
        assertThat(disabled.active()).isFalse();
        assertThat(partner.getTokenVersion()).isEqualTo(1);
    }

    @Test
    void resolveReferralCodeOnlyForApprovedPartners() {
        when(partners.findByReferralCodeIgnoreCase(anyString())).thenReturn(Optional.of(partner));
        assertThat(service.resolveReferralCodeIfKnown(" golyt-ref ")).isEqualTo("GOLYT-REF");

        partner.setStatus(PartnerStatus.DISABLED);
        assertThat(service.resolveReferralCodeIfKnown("GOLYT-REF")).isNull();
        when(partners.findByReferralCodeIgnoreCase(anyString())).thenReturn(Optional.empty());
        assertThat(service.resolveReferralCodeIfKnown("UNKNOWN")).isNull();
    }
}
