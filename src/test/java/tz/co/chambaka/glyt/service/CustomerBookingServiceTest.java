package tz.co.chambaka.glyt.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import tz.co.chambaka.glyt.domain.Bag;
import tz.co.chambaka.glyt.domain.Booking;
import tz.co.chambaka.glyt.domain.Customer;
import tz.co.chambaka.glyt.domain.Quotation;
import tz.co.chambaka.glyt.domain.enums.BagStatus;
import tz.co.chambaka.glyt.domain.enums.Role;
import tz.co.chambaka.glyt.repo.BagRepository;
import tz.co.chambaka.glyt.repo.BookingRepository;
import tz.co.chambaka.glyt.repo.CustomerAccountRepository;
import tz.co.chambaka.glyt.repo.CustomerRepository;
import tz.co.chambaka.glyt.repo.QuotationRepository;
import tz.co.chambaka.glyt.support.ServiceTestData;
import tz.co.chambaka.glyt.support.TestFixtures;
import tz.co.chambaka.glyt.web.ApiException;
import tz.co.chambaka.glyt.web.dto.GlytDtos.BookingInput;
import tz.co.chambaka.glyt.web.dto.GlytDtos.BookingView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.CustomerInput;
import tz.co.chambaka.glyt.web.dto.GlytDtos.CustomerRecord;

import java.util.List;
import java.util.Optional;
import java.util.stream.LongStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class CustomerBookingServiceTest {

    @Mock CustomerRepository customers;
    @Mock BookingRepository bookings;
    @Mock BagRepository bags;
    @Mock CustomerAccountRepository accounts;
    @Mock QuotationRepository quotations;
    @Mock BagService bagService;
    @Mock CodeGenerator codes;
    @Mock StaffContext staff;

    private CustomerBookingService service;
    private Quotation quotation;

    @BeforeEach
    void setUp() {
        service = new CustomerBookingService(customers, bookings, bags, accounts, quotations, bagService, codes, staff);
        when(customers.save(any(Customer.class))).thenAnswer(ServiceTestData.assignId(9L));
        when(customers.findByPassportNumberIgnoreCaseAndNationalityIgnoreCase(any(), any())).thenReturn(Optional.empty());
        when(bookings.save(any(Booking.class))).thenAnswer(ServiceTestData.assignId(3L));
        when(codes.next("customer", "CU-", 6)).thenReturn("CU-000009");
        when(codes.next("booking", "BK-", 6)).thenReturn("BK-000003");
        quotation = new Quotation();
        quotation.setId(11L);
        quotation.setAmountMinor(100_000);
        quotation.setCurrency("TZS");
        quotation.setExpiresAt(java.time.Instant.now().plusSeconds(3_600));
        when(quotations.findById(11L)).thenReturn(Optional.of(quotation));
    }

    private static CustomerInput customerInput() {
        return new CustomerInput(" Jane ", " 0712 ", " j@x.com ", " TZ ", " P123 ");
    }

    private static BookingInput bookingInput(Long customerId) {
        return new BookingInput(customerId, 11L, " KQ 1 ", "2026-03-01", "2026-03-02", "2026-03-04", " PW 1 ", "  ", null, " Hotel ", " n ",
                null, null, null, null, null, null, null, null);
    }

    private static BookingInput bookingInput(Long customerId, Long quotationId, String flight, String kia, String znz, String dep,
                                             String znzFlight, String operator, String ref, String hotel, String notes) {
        return new BookingInput(customerId, quotationId, flight, kia, znz, dep, znzFlight, operator, ref, hotel, notes,
                null, null, null, null, null, null, null, null);
    }

    private static void api(Runnable action, HttpStatus status, String message) {
        ApiException ex = ServiceTestData.expectApi(action);
        assertThat(ex.status()).isEqualTo(status);
        assertThat(ex.getMessage()).contains(message);
    }

    // ---- createCustomer ----

    @Test
    void createCustomerPersistsTrimmedValues() {
        CustomerRecord record = service.createCustomer(customerInput());

        ArgumentCaptor<Customer> saved = ArgumentCaptor.forClass(Customer.class);
        verify(customers).save(saved.capture());
        assertThat(saved.getValue().getCustomerNumber()).isEqualTo("CU-000009");
        assertThat(record.fullName()).isEqualTo("Jane");
        assertThat(record.phone()).isEqualTo("0712");
        assertThat(record.nationality()).isEqualTo("TZ");
        assertThat(record.passportNumber()).isEqualTo("P123");
        verify(staff).require(Role.ADMIN, Role.KIA_OFFICER);
        verify(customers).findByPassportNumberIgnoreCaseAndNationalityIgnoreCase("P123", "TZ");
    }

    @Test
    void createCustomerUpdatesReturningTraveller() {
        Customer existing = ServiceTestData.customer(4L);
        when(customers.findByPassportNumberIgnoreCaseAndNationalityIgnoreCase("P123", "TZ"))
                .thenReturn(Optional.of(existing));
        when(customers.save(any(Customer.class))).thenAnswer(invocation -> invocation.getArgument(0));

        CustomerRecord record = service.createCustomer(new CustomerInput(" Jane Doe ", " 0712999 ", " jane@x.com ", " tz ", " p123 "));

        assertThat(record.id()).isEqualTo(4L);
        assertThat(record.customerNumber()).isEqualTo("CUS-4");
        assertThat(record.fullName()).isEqualTo("Jane Doe");
        assertThat(record.phone()).isEqualTo("0712999");
        assertThat(record.email()).isEqualTo("jane@x.com");
        verify(codes, org.mockito.Mockito.never()).next("customer", "CU-", 6);
    }

    @Test
    void createCustomerValidatesEachField() {
        api(() -> service.createCustomer(new CustomerInput(null, "1", "e", "n", "p")), HttpStatus.BAD_REQUEST, "Full name");
        api(() -> service.createCustomer(new CustomerInput("a", null, "e", "n", "p")), HttpStatus.BAD_REQUEST, "Mobile number");
        api(() -> service.createCustomer(new CustomerInput("a", "1", null, "n", "p")), HttpStatus.BAD_REQUEST, "Email");
        api(() -> service.createCustomer(new CustomerInput("a", "1", "e", "", "p")), HttpStatus.BAD_REQUEST, "Nationality");
        api(() -> service.createCustomer(new CustomerInput("a", "1", "e", "n", " ")), HttpStatus.BAD_REQUEST, "Passport number");
    }

    @Test
    void createCustomerPropagatesPermissionFailure() {
        doThrow(new ApiException(HttpStatus.FORBIDDEN, "no")).when(staff).require(Role.ADMIN, Role.KIA_OFFICER);
        api(() -> service.createCustomer(customerInput()), HttpStatus.FORBIDDEN, "no");
        verify(customers, org.mockito.Mockito.never()).save(any());
    }

    // ---- getCustomer / search ----

    @Test
    void getCustomerReturnsRecord() {
        when(customers.findById(1L)).thenReturn(Optional.of(ServiceTestData.customer(1L)));
        assertThat(service.getCustomer(1L).customerNumber()).isEqualTo("CUS-1");
        verify(staff).requireStaff();
    }

    @Test
    void getCustomerNotFound() {
        when(customers.findById(2L)).thenReturn(Optional.empty());
        api(() -> service.getCustomer(2L), HttpStatus.NOT_FOUND, "Customer was not found");
    }

    @Test
    void searchWithBlankTermReturnsFirstHundredCustomers() {
        List<Customer> many = LongStream.rangeClosed(1, 120).mapToObj(ServiceTestData::customer).toList();
        when(customers.findAll()).thenReturn(many);
        assertThat(service.searchCustomers(null)).hasSize(100);
        assertThat(service.searchCustomers("   ")).hasSize(100);
    }

    @Test
    void searchWithTermUsesLikePattern() {
        when(customers.search("%jane%", PageRequest.of(0, 50))).thenReturn(List.of(ServiceTestData.customer(1L)));
        assertThat(service.searchCustomers("  JANE ")).hasSize(1);
    }

    @Test
    void updateCustomerPersistsChanges() {
        Customer existing = ServiceTestData.customer(4L);
        when(customers.findById(4L)).thenReturn(Optional.of(existing));
        when(customers.findByPassportNumberIgnoreCaseAndNationalityIgnoreCase("P999", "KE")).thenReturn(Optional.empty());
        when(customers.save(any(Customer.class))).thenAnswer(invocation -> invocation.getArgument(0));

        CustomerRecord record = service.updateCustomer(4L, new CustomerInput(" Asha ", " 0711 ", " a@x.com ", " ke ", " p999 "));

        assertThat(record.fullName()).isEqualTo("Asha");
        assertThat(record.phone()).isEqualTo("0711");
        assertThat(record.email()).isEqualTo("a@x.com");
        assertThat(record.nationality()).isEqualTo("KE");
        assertThat(record.passportNumber()).isEqualTo("P999");
    }

    @Test
    void updateCustomerRejectsPassportClash() {
        Customer existing = ServiceTestData.customer(4L);
        Customer other = ServiceTestData.customer(8L);
        when(customers.findById(4L)).thenReturn(Optional.of(existing));
        when(customers.findByPassportNumberIgnoreCaseAndNationalityIgnoreCase("P999", "KE")).thenReturn(Optional.of(other));
        api(() -> service.updateCustomer(4L, new CustomerInput("Asha", "0711", "a@x.com", "KE", "P999")),
                HttpStatus.CONFLICT, "Another customer already uses");
    }

    // ---- bookings ----

    @Test
    void createBookingStoresOptionalFieldsAsNullWhenBlank() {
        Customer customer = ServiceTestData.customer(4L);
        when(customers.findById(4L)).thenReturn(Optional.of(customer));

        BookingView view = service.createBooking(bookingInput(4L));

        ArgumentCaptor<Booking> saved = ArgumentCaptor.forClass(Booking.class);
        verify(bookings).save(saved.capture());
        Booking booking = saved.getValue();
        assertThat(booking.getBookingNumber()).isEqualTo("BK-000003");
        assertThat(booking.getStatus()).isEqualTo("PENDING_PAYMENT");
        assertThat(booking.getQuotation()).isSameAs(quotation);
        assertThat(booking.getTourOperator()).isNull();
        assertThat(booking.getBookingReference()).isNull();
        assertThat(booking.getZanzibarFlight()).isEqualTo("PW 1");
        assertThat(booking.getChannel()).isEqualTo("WALK_IN");
        assertThat(view.customerId()).isEqualTo(4L);
        assertThat(view.quotationId()).isEqualTo(11L);
        assertThat(view.internationalArrivalFlight()).isEqualTo("KQ 1");
        assertThat(view.zanzibarHotel()).isEqualTo("Hotel");
        assertThat(view.channel()).isEqualTo("WALK_IN");
        assertThat(view.amendmentApproved()).isFalse();
    }

    @Test
    void approveAmendmentRequiresAdminAndClearsHold() {
        Booking booking = ServiceTestData.booking(3L, ServiceTestData.customer(4L));
        booking.setAmendmentApproved(false);
        booking.setIntakeHoldReason("held");
        when(bookings.findById(3L)).thenReturn(Optional.of(booking));

        BookingView view = service.approveAmendment(3L);

        verify(staff).require(Role.ADMIN);
        assertThat(booking.isAmendmentApproved()).isTrue();
        assertThat(booking.getIntakeHoldReason()).isNull();
        assertThat(view.amendmentApproved()).isTrue();
    }

    @Test
    void createBookingRequiresCustomerId() {
        api(() -> service.createBooking(bookingInput(null)), HttpStatus.BAD_REQUEST, "Customer is required");
    }

    @Test
    void createBookingRequiresQuotationAndHotel() {
        when(customers.findById(4L)).thenReturn(Optional.of(ServiceTestData.customer(4L)));
        api(() -> service.createBooking(bookingInput(4L, null, "KQ", "2026-03-01", "2026-03-02", "2026-03-04", null, null, null, "Hotel", null)),
                HttpStatus.BAD_REQUEST, "quotation is required");
        api(() -> service.createBooking(bookingInput(4L, 11L, "KQ", "2026-03-01", "2026-03-02", "2026-03-04", null, null, null, null, null)),
                HttpStatus.BAD_REQUEST, "Zanzibar hotel");
    }

    @Test
    void createBookingCustomerNotFound() {
        when(customers.findById(4L)).thenReturn(Optional.empty());
        api(() -> service.createBooking(bookingInput(4L)), HttpStatus.NOT_FOUND, "Customer was not found");
    }

    @Test
    void createBookingValidatesFlightAndDates() {
        when(customers.findById(4L)).thenReturn(Optional.of(ServiceTestData.customer(4L)));
        api(() -> service.createBooking(bookingInput(4L, 11L, null, "2026-03-01", "2026-03-02", "2026-03-04", null, null, null, "Hotel", null)),
                HttpStatus.BAD_REQUEST, "International arrival flight");
        api(() -> service.createBooking(bookingInput(4L, 11L, "KQ", "bad", "2026-03-02", "2026-03-04", null, null, null, "Hotel", null)),
                HttpStatus.BAD_REQUEST, "KIA arrival date");
        api(() -> service.createBooking(bookingInput(4L, 11L, "KQ", "2026-03-01", "bad", "2026-03-04", null, null, null, "Hotel", null)),
                HttpStatus.BAD_REQUEST, "Zanzibar travel date");
    }

    @Test
    void getBookingFindsOrThrows() {
        Booking booking = ServiceTestData.booking(5L, ServiceTestData.customer(1L));
        when(bookings.findById(5L)).thenReturn(Optional.of(booking));
        when(bookings.findById(6L)).thenReturn(Optional.empty());
        assertThat(service.getBooking(5L).bookingNumber()).isEqualTo("BK-5");
        api(() -> service.getBooking(6L), HttpStatus.NOT_FOUND, "Booking was not found");
    }

    @Test
    void listBookingsFiltersByCustomerWhenProvided() {
        Booking booking = ServiceTestData.booking(5L, ServiceTestData.customer(1L));
        when(bookings.findAll()).thenReturn(List.of(booking, booking));
        when(bookings.findByCustomerIdOrderByCreatedAtDesc(1L)).thenReturn(List.of(booking));
        assertThat(service.listBookings(null)).hasSize(2);
        assertThat(service.listBookings(1L)).hasSize(1);
    }

    @Test
    void deleteCustomerRemovesWhenNoBookingsOrAccount() {
        Customer customer = ServiceTestData.customer(9L);
        when(customers.findById(9L)).thenReturn(Optional.of(customer));
        when(accounts.existsByCustomerId(9L)).thenReturn(false);
        when(bookings.findByCustomerIdOrderByCreatedAtDesc(9L)).thenReturn(List.of());

        service.deleteCustomer(9L);

        verify(customers).delete(customer);
    }

    @Test
    void deleteCustomerBlocksWebsiteAccount() {
        when(customers.findById(9L)).thenReturn(Optional.of(ServiceTestData.customer(9L)));
        when(accounts.existsByCustomerId(9L)).thenReturn(true);
        api(() -> service.deleteCustomer(9L), HttpStatus.BAD_REQUEST, "website account");
        verify(customers, never()).delete(any());
    }

    @Test
    void deleteCustomerBlocksWhenBookingsExistForNonAdmin() {
        when(staff.principal()).thenReturn(TestFixtures.authUser(TestFixtures.staff(Role.KIA_OFFICER, "KIA")));
        when(customers.findById(9L)).thenReturn(Optional.of(ServiceTestData.customer(9L)));
        when(accounts.existsByCustomerId(9L)).thenReturn(false);
        when(bookings.findByCustomerIdOrderByCreatedAtDesc(9L))
                .thenReturn(List.of(ServiceTestData.booking(1L, ServiceTestData.customer(9L))));
        api(() -> service.deleteCustomer(9L), HttpStatus.BAD_REQUEST, "bookings");
        verify(customers, never()).delete(any());
    }

    @Test
    void deleteCustomerAdminCascadesBookings() {
        Customer customer = ServiceTestData.customer(9L);
        Booking booking = ServiceTestData.booking(1L, customer);
        when(staff.principal()).thenReturn(TestFixtures.authUser(TestFixtures.staff(Role.ADMIN, "KIA")));
        when(customers.findById(9L)).thenReturn(Optional.of(customer));
        when(accounts.existsByCustomerId(9L)).thenReturn(false);
        when(bookings.findByCustomerIdOrderByCreatedAtDesc(9L)).thenReturn(List.of(booking));
        when(bookings.findById(1L)).thenReturn(Optional.of(booking));
        when(bags.findByBookingId(1L)).thenReturn(List.of());

        service.deleteCustomer(9L);

        verify(bookings).delete(booking);
        verify(customers).delete(customer);
    }

    @Test
    void deleteBookingRemovesBagsThenBooking() {
        Booking booking = ServiceTestData.booking(5L, ServiceTestData.customer(1L));
        Bag bag = ServiceTestData.bag(11L, BagStatus.BOOKED);
        when(bookings.findById(5L)).thenReturn(Optional.of(booking));
        when(bags.findByBookingId(5L)).thenReturn(List.of(bag));

        service.deleteBooking(5L);

        verify(bagService).assertDeletable(bag);
        verify(bagService).delete(11L);
        verify(bookings).delete(booking);
    }

    @Test
    void deleteBookingStopsWhenBagNotDeletable() {
        Booking booking = ServiceTestData.booking(5L, ServiceTestData.customer(1L));
        Bag bag = ServiceTestData.bag(11L, BagStatus.HANDED_AIRLINE);
        when(bookings.findById(5L)).thenReturn(Optional.of(booking));
        when(bags.findByBookingId(5L)).thenReturn(List.of(bag));
        doThrow(new ApiException(HttpStatus.BAD_REQUEST, "handed to the airline"))
                .when(bagService).assertDeletable(bag);

        api(() -> service.deleteBooking(5L), HttpStatus.BAD_REQUEST, "handed to the airline");
        verify(bagService, never()).delete(any());
        verify(bookings, never()).delete(any());
    }

    @Test
    void deleteBookingDeletesAdvancedBagsWhenAssertAllows() {
        Booking booking = ServiceTestData.booking(5L, ServiceTestData.customer(1L));
        Bag bag = ServiceTestData.bag(11L, BagStatus.READY);
        when(bookings.findById(5L)).thenReturn(Optional.of(booking));
        when(bags.findByBookingId(5L)).thenReturn(List.of(bag));

        service.deleteBooking(5L);

        verify(bagService).assertDeletable(bag);
        verify(bagService).delete(11L);
        verify(bookings).delete(booking);
    }
}
