package tz.co.chambaka.glyt.service;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tz.co.chambaka.glyt.domain.Booking;
import tz.co.chambaka.glyt.domain.Customer;
import tz.co.chambaka.glyt.domain.Manifest;
import tz.co.chambaka.glyt.domain.Partner;
import tz.co.chambaka.glyt.domain.PaymentTransaction;
import tz.co.chambaka.glyt.domain.Shipment;
import tz.co.chambaka.glyt.repo.BagRepository;
import tz.co.chambaka.glyt.repo.BookingRepository;
import tz.co.chambaka.glyt.repo.CustomerRepository;
import tz.co.chambaka.glyt.repo.ManifestRepository;
import tz.co.chambaka.glyt.repo.PartnerRepository;
import tz.co.chambaka.glyt.repo.PaymentTransactionRepository;
import tz.co.chambaka.glyt.repo.ShipmentRepository;
import tz.co.chambaka.glyt.web.dto.GlytDtos.SearchHit;
import tz.co.chambaka.glyt.web.dto.GlytDtos.SearchResults;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
public class UniversalSearchService {

    private final StaffContext staff;
    private final BagRepository bags;
    private final BagQueryService bagQueries;
    private final BookingRepository bookings;
    private final CustomerRepository customers;
    private final PartnerRepository partners;
    private final ManifestRepository manifests;
    private final ShipmentRepository shipments;
    private final PaymentTransactionRepository payments;

    public UniversalSearchService(
            StaffContext staff,
            BagRepository bags,
            BagQueryService bagQueries,
            BookingRepository bookings,
            CustomerRepository customers,
            PartnerRepository partners,
            ManifestRepository manifests,
            ShipmentRepository shipments,
            PaymentTransactionRepository payments
    ) {
        this.staff = staff;
        this.bags = bags;
        this.bagQueries = bagQueries;
        this.bookings = bookings;
        this.customers = customers;
        this.partners = partners;
        this.manifests = manifests;
        this.shipments = shipments;
        this.payments = payments;
    }

    @Transactional(readOnly = true)
    public SearchResults search(String q) {
        staff.requireStaff();
        String term = q == null ? "" : q.trim();
        if (term.length() < 2) {
            return new SearchResults(term, List.of());
        }
        String needle = term.toLowerCase(Locale.ROOT);
        List<SearchHit> hits = new ArrayList<>();

        bags.search("%" + needle + "%", PageRequest.of(0, 12)).stream()
                .map(bagQueries::summary)
                .forEach(bag -> hits.add(new SearchHit(
                        "BAG",
                        String.valueOf(bag.id()),
                        bag.code(),
                        bag.customerName() + " · " + bag.statusLabel(),
                        "bags:" + bag.id()
                )));

        for (Booking booking : bookings.findAll()) {
            if (hits.size() >= 40) break;
            if (matches(needle, booking.getBookingNumber(), booking.getBookingReference(), booking.getZanzibarHotel())) {
                hits.add(new SearchHit(
                        "BOOKING",
                        String.valueOf(booking.getId()),
                        booking.getBookingNumber(),
                        (booking.getCustomer() == null ? "" : booking.getCustomer().getFullName())
                                + " · " + booking.getStatus(),
                        "bookings:" + booking.getId()
                ));
            }
        }

        for (Customer customer : customers.findAll()) {
            if (hits.size() >= 40) break;
            if (matches(needle, customer.getFullName(), customer.getPhone(), customer.getEmail(),
                    customer.getCustomerNumber(), customer.getPassportNumber())) {
                hits.add(new SearchHit(
                        "CUSTOMER",
                        String.valueOf(customer.getId()),
                        customer.getFullName(),
                        customer.getPhone() == null ? customer.getEmail() : customer.getPhone(),
                        "customers:" + customer.getId()
                ));
            }
        }

        for (Partner partner : partners.findAll()) {
            if (hits.size() >= 40) break;
            if (matches(needle, partner.getLegalName(), partner.getDisplayName(), partner.getEmail(), partner.getReferralCode())) {
                String name = partner.getDisplayName() == null || partner.getDisplayName().isBlank()
                        ? partner.getLegalName()
                        : partner.getDisplayName();
                hits.add(new SearchHit(
                        "PARTNER",
                        String.valueOf(partner.getId()),
                        name,
                        partner.getEmail(),
                        "partners:" + partner.getId()
                ));
            }
        }

        for (Manifest manifest : manifests.findAllByOrderByCreatedAtDesc()) {
            if (hits.size() >= 40) break;
            if (matches(needle, manifest.getNumber(), manifest.getAirline(), manifest.getFlightNumber())) {
                hits.add(new SearchHit(
                        "MANIFEST",
                        String.valueOf(manifest.getId()),
                        manifest.getNumber(),
                        manifest.getAirline() + " " + manifest.getFlightNumber(),
                        "manifests:" + manifest.getId()
                ));
            }
        }

        for (Shipment shipment : shipments.findAll()) {
            if (hits.size() >= 40) break;
            if (matches(needle, shipment.getCode(), shipment.getAwbNumber(), shipment.getInvoiceNumber(), shipment.getPaymentReference())) {
                hits.add(new SearchHit(
                        "SHIPMENT",
                        String.valueOf(shipment.getId()),
                        shipment.getCode(),
                        shipment.getAwbNumber() == null ? shipment.getStatus().name() : "AWB " + shipment.getAwbNumber(),
                        "shipments:" + shipment.getId()
                ));
            }
        }

        for (PaymentTransaction payment : payments.findAll()) {
            if (hits.size() >= 40) break;
            if (matches(needle, payment.getExternalRef(), payment.getReceiptNumber(), String.valueOf(payment.getId()))) {
                hits.add(new SearchHit(
                        "PAYMENT",
                        String.valueOf(payment.getId()),
                        "Payment #" + payment.getId(),
                        payment.getStatus() + " · " + payment.getAmountMinor() + " " + payment.getCurrency(),
                        "payments:" + payment.getId()
                ));
            }
        }

        return new SearchResults(term, hits.stream().limit(40).toList());
    }

    private static boolean matches(String needle, String... values) {
        for (String value : values) {
            if (value != null && value.toLowerCase(Locale.ROOT).contains(needle)) {
                return true;
            }
        }
        return false;
    }
}
