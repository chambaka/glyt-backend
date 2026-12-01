package tz.co.chambaka.glyt.service;

import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tz.co.chambaka.glyt.domain.Bag;
import tz.co.chambaka.glyt.domain.Booking;
import tz.co.chambaka.glyt.domain.Customer;
import tz.co.chambaka.glyt.domain.Quotation;
import tz.co.chambaka.glyt.domain.enums.Role;
import tz.co.chambaka.glyt.repo.BagRepository;
import tz.co.chambaka.glyt.repo.BookingRepository;
import tz.co.chambaka.glyt.repo.CustomerAccountRepository;
import tz.co.chambaka.glyt.repo.CustomerRepository;
import tz.co.chambaka.glyt.repo.QuotationRepository;
import tz.co.chambaka.glyt.web.ApiException;
import tz.co.chambaka.glyt.web.dto.GlytDtos.BookingInput;
import tz.co.chambaka.glyt.web.dto.GlytDtos.BookingView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.CustomerInput;
import tz.co.chambaka.glyt.web.dto.GlytDtos.CustomerRecord;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Service
public class CustomerBookingService {

    private final CustomerRepository customers;
    private final BookingRepository bookings;
    private final BagRepository bags;
    private final CustomerAccountRepository accounts;
    private final QuotationRepository quotations;
    private final BagService bagService;
    private final CodeGenerator codes;
    private final StaffContext staff;

    public CustomerBookingService(
            CustomerRepository customers,
            BookingRepository bookings,
            BagRepository bags,
            CustomerAccountRepository accounts,
            QuotationRepository quotations,
            BagService bagService,
            CodeGenerator codes,
            StaffContext staff
    ) {
        this.customers = customers;
        this.bookings = bookings;
        this.bags = bags;
        this.accounts = accounts;
        this.quotations = quotations;
        this.bagService = bagService;
        this.codes = codes;
        this.staff = staff;
    }

    @Transactional
    public CustomerRecord createCustomer(CustomerInput input) {
        staff.require(Role.ADMIN, Role.KIA_OFFICER);
        String nationality = Texts.required(input.nationality(), "Nationality").trim().toUpperCase();
        String passport = Texts.required(input.passportNumber(), "Passport number").trim().toUpperCase();
        Customer customer = customers.findByPassportNumberIgnoreCaseAndNationalityIgnoreCase(passport, nationality)
                .orElseGet(() -> {
                    Customer created = new Customer();
                    created.setCustomerNumber(codes.next("customer", "CU-", 6));
                    created.setPassportNumber(passport);
                    created.setNationality(nationality);
                    return created;
                });
        customer.setFullName(Texts.required(input.fullName(), "Full name"));
        customer.setPhone(Texts.required(input.phone(), "Mobile number"));
        customer.setEmail(Texts.required(input.email(), "Email"));
        customer.setNationality(nationality);
        customer.setPassportNumber(passport);
        customers.save(customer);
        return toCustomer(customer);
    }

    @Transactional(readOnly = true)
    public CustomerRecord getCustomer(Long id) {
        staff.requireStaff();
        return toCustomer(customers.findById(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Customer was not found.")));
    }

    @Transactional(readOnly = true)
    public List<CustomerRecord> searchCustomers(String q) {
        staff.requireStaff();
        String term = q == null ? "" : q.trim().toLowerCase();
        if (term.isEmpty()) {
            return customers.findAll().stream().limit(100).map(this::toCustomer).toList();
        }
        return customers.search("%" + term + "%", PageRequest.of(0, 50)).stream().map(this::toCustomer).toList();
    }

    @Transactional
    public CustomerRecord updateCustomer(Long id, CustomerInput input) {
        staff.require(Role.ADMIN, Role.KIA_OFFICER);
        Customer customer = customers.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Customer was not found."));
        String nationality = Texts.required(input.nationality(), "Nationality").trim().toUpperCase();
        String passport = Texts.required(input.passportNumber(), "Passport number").trim().toUpperCase();
        customers.findByPassportNumberIgnoreCaseAndNationalityIgnoreCase(passport, nationality).ifPresent(other -> {
            if (!other.getId().equals(id)) {
                throw new ApiException(HttpStatus.CONFLICT, "Another customer already uses that passport and nationality.");
            }
        });
        customer.setFullName(Texts.required(input.fullName(), "Full name"));
        customer.setPhone(Texts.required(input.phone(), "Mobile number"));
        customer.setEmail(Texts.required(input.email(), "Email"));
        customer.setNationality(nationality);
        customer.setPassportNumber(passport);
        customers.save(customer);
        return toCustomer(customer);
    }

    @Transactional
    public void deleteCustomer(Long id) {
        staff.require(Role.ADMIN, Role.KIA_OFFICER);
        Customer customer = customers.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Customer was not found."));
        if (accounts.existsByCustomerId(id)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "This customer has a website account and cannot be deleted.");
        }
        List<Booking> related = new ArrayList<>(bookings.findByCustomerIdOrderByCreatedAtDesc(id));
        if (!related.isEmpty()) {
            if (staff.principal().role() != Role.ADMIN) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Delete this customer's bookings before deleting the customer.");
            }
            for (Booking booking : related) {
                deleteBooking(booking.getId());
            }
        }
        customers.delete(customer);
    }

    @Transactional
    public BookingView createBooking(BookingInput input) {
        staff.require(Role.ADMIN, Role.KIA_OFFICER);
        if (input.customerId() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Customer is required.");
        }
        if (input.quotationId() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "A quotation is required before creating a paid booking.");
        }
        Customer customer = customers.findById(input.customerId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Customer was not found."));
        Quotation quotation = quotations.findById(input.quotationId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Quotation was not found."));
        if (quotation.getExpiresAt() != null && quotation.getExpiresAt().isBefore(Instant.now())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Quotation has expired.");
        }
        Booking booking = new Booking();
        booking.setBookingNumber(codes.next("booking", "BK-", 6));
        booking.setCustomer(customer);
        booking.setQuotation(quotation);
        booking.setStatus("PENDING_PAYMENT");
        booking.setInternationalArrivalFlight(Texts.required(input.internationalArrivalFlight(), "International arrival flight"));
        BagTravelWindow.applyStayDates(booking, input.kiaArrivalDate(), input.zanzibarTravelDate(), input.zanzibarDepartureDate());
        booking.setZanzibarFlight(Texts.optional(input.zanzibarFlight()));
        booking.setTourOperator(Texts.optional(input.tourOperator()));
        booking.setBookingReference(Texts.optional(input.bookingReference()));
        booking.setZanzibarHotel(Texts.required(input.zanzibarHotel(), "Zanzibar hotel"));
        booking.setNotes(Texts.optional(input.notes()));
        applyAcquisition(booking, input.channel(), input.acquisitionSource(), input.referralCode(),
                input.estimatedBagCount(), input.estimatedWeightKgPerBag(), input.countryOfResidence(),
                input.termsAccepted(), input.personalEffectsDeclared(), "WALK_IN");
        bookings.save(booking);
        return toBooking(booking);
    }

    @Transactional
    public BookingView approveAmendment(Long id) {
        staff.require(Role.ADMIN);
        Booking booking = bookings.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Booking was not found."));
        booking.setAmendmentApproved(true);
        booking.setIntakeHoldReason(null);
        bookings.save(booking);
        return toBooking(booking);
    }

    @Transactional(readOnly = true)
    public BookingView getBooking(Long id) {
        return toBooking(bookings.findById(id).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Booking was not found.")));
    }

    @Transactional(readOnly = true)
    public List<BookingView> listBookings(Long customerId) {
        List<Booking> rows = customerId == null ? bookings.findAll() : bookings.findByCustomerIdOrderByCreatedAtDesc(customerId);
        return rows.stream().map(this::toBooking).toList();
    }

    @Transactional
    public void deleteBooking(Long id) {
        staff.require(Role.ADMIN, Role.KIA_OFFICER);
        Booking booking = bookings.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Booking was not found."));
        List<Bag> related = new ArrayList<>(bags.findByBookingId(id));
        for (Bag bag : related) {
            bagService.assertDeletable(bag);
        }
        for (Bag bag : related) {
            bagService.delete(bag.getId());
        }
        bookings.delete(booking);
    }

    static void applyAcquisition(
            Booking booking,
            String channel,
            String acquisitionSource,
            String referralCode,
            Integer estimatedBagCount,
            Double estimatedWeightKgPerBag,
            String countryOfResidence,
            Boolean termsAccepted,
            Boolean personalEffectsDeclared,
            String defaultChannel
    ) {
        String resolved = Texts.optional(channel);
        booking.setChannel(resolved == null ? defaultChannel : resolved.trim().toUpperCase());
        booking.setAcquisitionSource(Texts.optional(acquisitionSource));
        booking.setReferralCode(Texts.optional(referralCode));
        booking.setEstimatedBagCount(estimatedBagCount);
        booking.setEstimatedWeightKgPerBag(estimatedWeightKgPerBag);
        booking.setCountryOfResidence(Texts.optional(countryOfResidence));
        if (Boolean.TRUE.equals(termsAccepted)) {
            booking.setTermsAcceptedAt(Instant.now());
        }
        booking.setPersonalEffectsDeclared(Boolean.TRUE.equals(personalEffectsDeclared));
    }

    private CustomerRecord toCustomer(Customer customer) {
        return new CustomerRecord(customer.getId(), customer.getCustomerNumber(), customer.getFullName(), customer.getPhone(), customer.getEmail(), customer.getNationality(), customer.getPassportNumber());
    }

    private BookingView toBooking(Booking booking) {
        var window = BagTravelWindow.tryForBooking(booking);
        return new BookingView(
                booking.getId(),
                booking.getBookingNumber(),
                booking.getCustomer().getId(),
                booking.getCustomer().getFullName(),
                booking.getStatus(),
                booking.getQuotation() == null ? null : booking.getQuotation().getId(),
                booking.getInternationalArrivalFlight(),
                booking.getKiaArrivalDate(),
                booking.getZanzibarTravelDate(),
                booking.getZanzibarDepartureDate(),
                booking.getZanzibarFlight(),
                booking.getTourOperator(),
                booking.getBookingReference(),
                booking.getZanzibarHotel(),
                booking.getNotes(),
                window == null ? null : window.earliestIso(),
                window == null ? null : window.latestIso(),
                booking.getChannel(),
                booking.getAcquisitionSource(),
                booking.getReferralCode(),
                booking.getEstimatedBagCount(),
                booking.getEstimatedWeightKgPerBag(),
                booking.isAmendmentApproved(),
                booking.getIntakeHoldReason(),
                booking.getPartner() == null ? null : booking.getPartner().getId()
        );
    }
}
