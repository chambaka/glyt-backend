package tz.co.chambaka.glyt.web;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tz.co.chambaka.glyt.domain.enums.Role;
import tz.co.chambaka.glyt.service.CustomerBookingService;
import tz.co.chambaka.glyt.service.CustomerPortalService;
import tz.co.chambaka.glyt.service.StaffContext;
import tz.co.chambaka.glyt.web.dto.GlytDtos.BookingInput;
import tz.co.chambaka.glyt.web.dto.GlytDtos.BookingView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.CustomerInput;
import tz.co.chambaka.glyt.web.dto.GlytDtos.CustomerRecord;
import tz.co.chambaka.glyt.web.dto.GlytDtos.QuoteRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.QuotationView;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
public class CustomerController {

    private final CustomerBookingService service;
    private final CustomerPortalService portal;
    private final StaffContext staff;

    public CustomerController(CustomerBookingService service, CustomerPortalService portal, StaffContext staff) {
        this.service = service;
        this.portal = portal;
        this.staff = staff;
    }

    /** Desk pricing: catalog quote without a website account. */
    @PostMapping("/staff/quotations")
    public QuotationView staffQuote(@RequestBody QuoteRequest request) {
        staff.require(Role.ADMIN, Role.KIA_OFFICER);
        return portal.createQuote(request, false);
    }

    @GetMapping("/customers")
    public List<CustomerRecord> search(@RequestParam(required = false) String q) {
        return service.searchCustomers(q);
    }

    @PostMapping("/customers")
    public CustomerRecord create(@RequestBody CustomerInput request) {
        return service.createCustomer(request);
    }

    @GetMapping("/customers/{id}")
    public CustomerRecord get(@PathVariable Long id) {
        return service.getCustomer(id);
    }

    @PutMapping("/customers/{id}")
    public CustomerRecord update(@PathVariable Long id, @RequestBody CustomerInput request) {
        return service.updateCustomer(id, request);
    }

    @DeleteMapping("/customers/{id}")
    public ResponseEntity<Void> deleteCustomer(@PathVariable Long id) {
        service.deleteCustomer(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/bookings")
    public List<BookingView> bookings(@RequestParam(required = false) Long customerId) {
        staff.requireStaff();
        return service.listBookings(customerId);
    }

    @PostMapping("/bookings")
    public BookingView createBooking(@RequestBody BookingInput request) {
        return service.createBooking(request);
    }

    @GetMapping("/bookings/{id}")
    public BookingView booking(@PathVariable Long id) {
        staff.requireStaff();
        return service.getBooking(id);
    }

    @PostMapping("/bookings/{id}/approve-amendment")
    public BookingView approveAmendment(@PathVariable Long id) {
        return service.approveAmendment(id);
    }

    @DeleteMapping("/bookings/{id}")
    public ResponseEntity<Void> deleteBooking(@PathVariable Long id) {
        service.deleteBooking(id);
        return ResponseEntity.noContent().build();
    }
}
