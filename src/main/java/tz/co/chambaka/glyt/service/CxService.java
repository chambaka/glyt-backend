package tz.co.chambaka.glyt.service;

import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tz.co.chambaka.glyt.domain.AmendmentRequest;
import tz.co.chambaka.glyt.domain.Bag;
import tz.co.chambaka.glyt.domain.Booking;
import tz.co.chambaka.glyt.domain.CaseBag;
import tz.co.chambaka.glyt.domain.CaseInteraction;
import tz.co.chambaka.glyt.domain.Customer;
import tz.co.chambaka.glyt.domain.SupportCase;
import tz.co.chambaka.glyt.domain.SupportTicket;
import tz.co.chambaka.glyt.domain.UserAccount;
import tz.co.chambaka.glyt.domain.enums.OpsEnums.AmendmentStatus;
import tz.co.chambaka.glyt.domain.enums.OpsEnums.CaseStatus;
import tz.co.chambaka.glyt.domain.enums.OpsEnums.InteractionChannel;
import tz.co.chambaka.glyt.domain.enums.OpsEnums.Priority;
import tz.co.chambaka.glyt.domain.enums.Role;
import tz.co.chambaka.glyt.repo.AmendmentRequestRepository;
import tz.co.chambaka.glyt.repo.BagRepository;
import tz.co.chambaka.glyt.repo.BookingRepository;
import tz.co.chambaka.glyt.repo.CaseBagRepository;
import tz.co.chambaka.glyt.repo.CaseInteractionRepository;
import tz.co.chambaka.glyt.repo.CustomerRepository;
import tz.co.chambaka.glyt.repo.SupportCaseRepository;
import tz.co.chambaka.glyt.repo.UserAccountRepository;
import tz.co.chambaka.glyt.web.ApiException;
import tz.co.chambaka.glyt.web.dto.GlytDtos.AmendmentCreateRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.AmendmentDecideRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.AmendmentRequestView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.CaseInteractionRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.CaseInteractionView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.CxSearchHit;
import tz.co.chambaka.glyt.web.dto.GlytDtos.SupportCaseCreateRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.SupportCaseDetail;
import tz.co.chambaka.glyt.web.dto.GlytDtos.SupportCasePatchRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.SupportCaseSummary;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
public class CxService {

    private static final Set<CaseStatus> CLOSED = EnumSet.of(CaseStatus.RESOLVED, CaseStatus.CLOSED);

    private final SupportCaseRepository cases;
    private final CaseBagRepository caseBags;
    private final CaseInteractionRepository interactions;
    private final AmendmentRequestRepository amendments;
    private final CustomerRepository customers;
    private final BookingRepository bookings;
    private final BagRepository bags;
    private final UserAccountRepository users;
    private final CodeGenerator codes;
    private final StaffContext staff;
    private final Journal journal;

    public CxService(
            SupportCaseRepository cases,
            CaseBagRepository caseBags,
            CaseInteractionRepository interactions,
            AmendmentRequestRepository amendments,
            CustomerRepository customers,
            BookingRepository bookings,
            BagRepository bags,
            UserAccountRepository users,
            CodeGenerator codes,
            StaffContext staff,
            Journal journal
    ) {
        this.cases = cases;
        this.caseBags = caseBags;
        this.interactions = interactions;
        this.amendments = amendments;
        this.customers = customers;
        this.bookings = bookings;
        this.bags = bags;
        this.users = users;
        this.codes = codes;
        this.staff = staff;
        this.journal = journal;
    }

    private void requireCxAccess() {
        staff.require(Role.ADMIN, Role.CX_OFFICER, Role.READONLY);
    }

    private void requireCxWriter() {
        staff.require(Role.ADMIN, Role.CX_OFFICER);
    }

    @Transactional(readOnly = true)
    public List<SupportCaseSummary> listCases(String filter) {
        requireCxAccess();
        String queue = filter == null || filter.isBlank() ? "all" : filter.trim().toLowerCase(Locale.ROOT);
        List<SupportCase> rows = switch (queue) {
            case "mine" -> cases.findByOwnerIdOrderByUpdatedAtDesc(staff.principal().id());
            case "unassigned" -> cases.findByOwnerIsNullOrderByUpdatedAtDesc();
            case "overdue" -> cases.findOverdue(Instant.now(), CLOSED);
            case "critical" -> cases.findByPriorityAndStatusNotInOrderByUpdatedAtDesc(Priority.CRITICAL, CLOSED);
            case "lost" -> cases.findByCategoryIgnoreCaseOrderByUpdatedAtDesc("LOST_AND_FOUND");
            default -> cases.findAllByOrderByUpdatedAtDesc();
        };
        return rows.stream().map(this::toSummary).toList();
    }

    @Transactional
    public SupportCaseDetail createCase(SupportCaseCreateRequest request) {
        requireCxWriter();
        SupportCase row = new SupportCase();
        row.setCaseNumber(codes.next("case", "CX-", 6));
        row.setCategory(Texts.required(request.category(), "Category"));
        row.setPriority(request.priority() == null || request.priority().isBlank()
                ? Priority.NORMAL
                : Texts.parse(Priority.class, request.priority(), "Priority"));
        row.setDescription(Texts.required(request.description(), "Description"));
        row.setStatus(CaseStatus.OPEN);
        applyCustomerBookingBag(row, request.customerId(), request.bookingId(), request.bagId());
        row.setDueAt(parseDue(request.dueAt(), row.getPriority(), row.getCreatedAt()));
        cases.save(row);
        if (request.bagId() != null) {
            linkBag(row, bags.findById(request.bagId())
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Bag was not found.")));
        }
        journal.audit(null, staff.account(), "CX", "case opened " + row.getCaseNumber(), null, row.getCategory());
        return toDetail(row);
    }

    /**
     * Opens a CX queue case when a customer creates a SupportTicket (no staff principal required).
     */
    @Transactional
    public SupportCase openFromSupportTicket(SupportTicket ticket) {
        SupportCase row = new SupportCase();
        row.setCaseNumber(codes.next("case", "CX-", 6));
        row.setSupportTicket(ticket);
        row.setCategory("CUSTOMER_TICKET");
        row.setPriority(Priority.NORMAL);
        row.setStatus(CaseStatus.OPEN);
        row.setDescription(ticket.getSubject() + "\n\n" + ticket.getBody());
        if (ticket.getCustomerAccount() != null && ticket.getCustomerAccount().getCustomer() != null) {
            row.setCustomer(ticket.getCustomerAccount().getCustomer());
        }
        if (ticket.getBag() != null) {
            row.setCustomer(ticket.getBag().getCustomer());
            row.setBooking(ticket.getBag().getBooking());
        }
        row.setDueAt(defaultDue(Priority.NORMAL, row.getCreatedAt()));
        cases.save(row);
        if (ticket.getBag() != null) {
            linkBag(row, ticket.getBag());
        }
        return row;
    }

    @Transactional(readOnly = true)
    public SupportCaseDetail getCase(Long id) {
        requireCxAccess();
        return toDetail(requireCase(id));
    }

    @Transactional
    public SupportCaseDetail patchCase(Long id, SupportCasePatchRequest request) {
        requireCxWriter();
        SupportCase row = requireCase(id);
        if (request.ownerId() != null) {
            if (request.ownerId() <= 0) {
                row.setOwner(null);
                if (row.getStatus() == CaseStatus.ASSIGNED) {
                    row.setStatus(CaseStatus.OPEN);
                }
            } else {
                UserAccount owner = users.findById(request.ownerId())
                        .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Owner was not found."));
                row.setOwner(owner);
                if (row.getStatus() == CaseStatus.OPEN) {
                    row.setStatus(CaseStatus.ASSIGNED);
                }
            }
        }
        if (request.status() != null && !request.status().isBlank()) {
            CaseStatus status = Texts.parse(CaseStatus.class, request.status(), "Status");
            row.setStatus(status);
            if (CLOSED.contains(status)) {
                row.setResolvedAt(Instant.now());
                if (request.resolutionNotes() != null) {
                    row.setResolutionNotes(Texts.required(request.resolutionNotes(), "Resolution notes"));
                }
            } else {
                row.setResolvedAt(null);
            }
        }
        if (request.priority() != null && !request.priority().isBlank()) {
            row.setPriority(Texts.parse(Priority.class, request.priority(), "Priority"));
        }
        if (request.resolutionNotes() != null && !request.resolutionNotes().isBlank()
                && (request.status() == null || request.status().isBlank())) {
            row.setResolutionNotes(request.resolutionNotes().trim());
        }
        cases.save(row);
        journal.audit(null, staff.account(), "CX", "case updated " + row.getCaseNumber(),
                null, row.getStatus().name());
        return toDetail(row);
    }

    @Transactional
    public CaseInteractionView addInteraction(Long caseId, CaseInteractionRequest request) {
        requireCxWriter();
        SupportCase row = requireCase(caseId);
        if (CLOSED.contains(row.getStatus())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Reopen the case before adding interactions.");
        }
        CaseInteraction interaction = new CaseInteraction();
        interaction.setSupportCase(row);
        interaction.setOfficer(staff.account());
        interaction.setChannel(Texts.parse(InteractionChannel.class, request.channel(), "Channel"));
        interaction.setSummary(Texts.required(request.summary(), "Summary"));
        if (request.followUpAt() != null && !request.followUpAt().isBlank()) {
            interaction.setFollowUpAt(Instant.parse(request.followUpAt().trim()));
        }
        interactions.save(interaction);
        if (row.getStatus() == CaseStatus.OPEN || row.getStatus() == CaseStatus.ASSIGNED) {
            row.setStatus(CaseStatus.IN_PROGRESS);
            if (row.getOwner() == null) {
                row.setOwner(staff.account());
            }
            cases.save(row);
        }
        return toInteraction(interaction);
    }

    @Transactional
    public SupportCaseDetail reopen(Long id) {
        requireCxWriter();
        SupportCase row = requireCase(id);
        if (!CLOSED.contains(row.getStatus())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Only resolved or closed cases can be reopened.");
        }
        row.setStatus(CaseStatus.IN_PROGRESS);
        row.setResolvedAt(null);
        cases.save(row);
        journal.audit(null, staff.account(), "CX", "case reopened " + row.getCaseNumber(), "CLOSED", "IN_PROGRESS");
        return toDetail(row);
    }

    @Transactional(readOnly = true)
    public List<CxSearchHit> search(String q, boolean verified) {
        requireCxAccess();
        String term = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
        if (term.isEmpty()) {
            return List.of();
        }
        String like = "%" + term + "%";
        Map<String, CxSearchHit> hits = new LinkedHashMap<>();

        bookings.findByBookingNumberIgnoreCase(q.trim()).ifPresent(booking ->
                hits.putIfAbsent("booking:" + booking.getId(), bookingHit(booking, verified)));

        bags.findByCodeIgnoreCase(q.trim()).ifPresent(bag ->
                hits.putIfAbsent("bag:" + bag.getId(), bagHit(bag, verified)));

        for (Customer customer : customers.search(like, PageRequest.of(0, 25))) {
            hits.putIfAbsent("customer:" + customer.getId(), customerHit(customer, verified));
        }
        for (Bag bag : bags.search(like, PageRequest.of(0, 25))) {
            hits.putIfAbsent("bag:" + bag.getId(), bagHit(bag, verified));
            if (bag.getBooking() != null) {
                hits.putIfAbsent("booking:" + bag.getBooking().getId(), bookingHit(bag.getBooking(), verified));
            }
            if (bag.getCustomer() != null) {
                hits.putIfAbsent("customer:" + bag.getCustomer().getId(), customerHit(bag.getCustomer(), verified));
            }
        }
        return new ArrayList<>(hits.values());
    }

    @Transactional
    public AmendmentRequestView createAmendment(AmendmentCreateRequest request) {
        requireCxWriter();
        if (request.bookingId() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Booking is required.");
        }
        Booking booking = bookings.findById(request.bookingId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Booking was not found."));
        AmendmentRequest row = new AmendmentRequest();
        row.setBooking(booking);
        row.setRequestedChange(Texts.required(request.requestedChange(), "Requested change"));
        row.setStatus(AmendmentStatus.PENDING);
        row.setRequestedBy(staff.account());
        amendments.save(row);
        journal.audit(null, staff.account(), "CX", "amendment requested " + booking.getBookingNumber(),
                null, row.getRequestedChange());
        return toAmendment(row);
    }

    @Transactional(readOnly = true)
    public List<AmendmentRequestView> pendingAmendments() {
        requireCxAccess();
        return amendments.findByStatusOrderByCreatedAtAsc(AmendmentStatus.PENDING).stream()
                .map(this::toAmendment)
                .toList();
    }

    @Transactional
    public AmendmentRequestView decideAmendment(Long id, AmendmentDecideRequest request) {
        staff.require(Role.ADMIN, Role.ZNZ_OFFICER, Role.FINANCE_OFFICER);
        AmendmentRequest row = amendments.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Amendment request was not found."));
        if (row.getStatus() != AmendmentStatus.PENDING) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "This amendment has already been decided.");
        }
        row.setStatus(request.approved() ? AmendmentStatus.APPROVED : AmendmentStatus.REJECTED);
        row.setDecisionNotes(Texts.optional(request.decisionNotes()));
        row.setDecidedBy(staff.account());
        row.setDecidedAt(Instant.now());
        if (request.approved()) {
            Booking booking = row.getBooking();
            booking.setAmendmentApproved(true);
            booking.setIntakeHoldReason(null);
            bookings.save(booking);
        }
        amendments.save(row);
        journal.audit(null, staff.account(), "CX",
                "amendment " + row.getStatus().name().toLowerCase(Locale.ROOT) + " " + row.getBooking().getBookingNumber(),
                "PENDING", row.getDecisionNotes());
        return toAmendment(row);
    }

    private void applyCustomerBookingBag(SupportCase row, Long customerId, Long bookingId, Long bagId) {
        if (bagId != null) {
            Bag bag = bags.findById(bagId)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Bag was not found."));
            row.setCustomer(bag.getCustomer());
            row.setBooking(bag.getBooking());
            return;
        }
        if (bookingId != null) {
            Booking booking = bookings.findById(bookingId)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Booking was not found."));
            row.setBooking(booking);
            row.setCustomer(booking.getCustomer());
            return;
        }
        if (customerId != null) {
            row.setCustomer(customers.findById(customerId)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Customer was not found.")));
        }
    }

    private void linkBag(SupportCase row, Bag bag) {
        CaseBag link = new CaseBag();
        link.setSupportCase(row);
        link.setBag(bag);
        caseBags.save(link);
    }

    private SupportCase requireCase(Long id) {
        return cases.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Support case was not found."));
    }

    private Instant parseDue(String dueAt, Priority priority, Instant createdAt) {
        if (dueAt != null && !dueAt.isBlank()) {
            return Instant.parse(dueAt.trim());
        }
        return defaultDue(priority, createdAt);
    }

    private static Instant defaultDue(Priority priority, Instant createdAt) {
        Duration sla = switch (priority) {
            case CRITICAL -> Duration.ofHours(2);
            case HIGH -> Duration.ofHours(8);
            case NORMAL -> Duration.ofHours(24);
        };
        return createdAt.plus(sla);
    }

    private boolean overdue(SupportCase row) {
        return row.getDueAt() != null
                && !CLOSED.contains(row.getStatus())
                && Instant.now().isAfter(row.getDueAt());
    }

    private SupportCaseSummary toSummary(SupportCase row) {
        return new SupportCaseSummary(
                row.getId(),
                row.getCaseNumber(),
                row.getCategory(),
                row.getPriority().name(),
                row.getStatus().name(),
                row.getCustomer() == null ? null : row.getCustomer().getId(),
                row.getCustomer() == null ? null : row.getCustomer().getFullName(),
                row.getBooking() == null ? null : row.getBooking().getId(),
                row.getBooking() == null ? null : row.getBooking().getBookingNumber(),
                row.getOwner() == null ? null : row.getOwner().getId(),
                row.getOwner() == null ? null : row.getOwner().getFullName(),
                row.getDescription(),
                row.getDueAt() == null ? null : row.getDueAt().toString(),
                overdue(row),
                row.getCreatedAt().toString(),
                row.getUpdatedAt().toString(),
                row.getResolvedAt() == null ? null : row.getResolvedAt().toString()
        );
    }

    private SupportCaseDetail toDetail(SupportCase row) {
        List<CaseBag> linked = caseBags.findBySupportCaseId(row.getId());
        List<CaseInteractionView> notes = interactions.findBySupportCaseIdOrderByCreatedAtDesc(row.getId()).stream()
                .map(this::toInteraction)
                .toList();
        return new SupportCaseDetail(
                row.getId(),
                row.getCaseNumber(),
                row.getCategory(),
                row.getPriority().name(),
                row.getStatus().name(),
                row.getCustomer() == null ? null : row.getCustomer().getId(),
                row.getCustomer() == null ? null : row.getCustomer().getFullName(),
                row.getBooking() == null ? null : row.getBooking().getId(),
                row.getBooking() == null ? null : row.getBooking().getBookingNumber(),
                row.getOwner() == null ? null : row.getOwner().getId(),
                row.getOwner() == null ? null : row.getOwner().getFullName(),
                row.getDescription(),
                row.getDueAt() == null ? null : row.getDueAt().toString(),
                overdue(row),
                row.getResolutionNotes(),
                row.getCreatedAt().toString(),
                row.getUpdatedAt().toString(),
                row.getResolvedAt() == null ? null : row.getResolvedAt().toString(),
                linked.stream().map(link -> link.getBag().getId()).toList(),
                linked.stream().map(link -> link.getBag().getCode()).toList(),
                notes
        );
    }

    private CaseInteractionView toInteraction(CaseInteraction row) {
        return new CaseInteractionView(
                row.getId(),
                row.getSupportCase().getId(),
                row.getOfficer().getFullName(),
                row.getChannel().name(),
                row.getSummary(),
                row.getFollowUpAt() == null ? null : row.getFollowUpAt().toString(),
                row.getCreatedAt().toString()
        );
    }

    private AmendmentRequestView toAmendment(AmendmentRequest row) {
        return new AmendmentRequestView(
                row.getId(),
                row.getBooking().getId(),
                row.getBooking().getBookingNumber(),
                row.getRequestedChange(),
                row.getStatus().name(),
                row.getRequestedBy().getFullName(),
                row.getDecidedBy() == null ? null : row.getDecidedBy().getFullName(),
                row.getDecisionNotes(),
                row.getCreatedAt().toString(),
                row.getDecidedAt() == null ? null : row.getDecidedAt().toString()
        );
    }

    private CxSearchHit customerHit(Customer customer, boolean verified) {
        return new CxSearchHit(
                "CUSTOMER",
                customer.getId(),
                customer.getFullName(),
                customer.getCustomerNumber(),
                maskPhone(customer.getPhone(), verified),
                maskEmail(customer.getEmail(), verified),
                customer.getId(),
                null,
                null,
                null,
                null
        );
    }

    private CxSearchHit bookingHit(Booking booking, boolean verified) {
        Customer customer = booking.getCustomer();
        return new CxSearchHit(
                "BOOKING",
                booking.getId(),
                booking.getBookingNumber(),
                customer == null ? booking.getStatus() : customer.getFullName(),
                customer == null ? null : maskPhone(customer.getPhone(), verified),
                customer == null ? null : maskEmail(customer.getEmail(), verified),
                customer == null ? null : customer.getId(),
                booking.getId(),
                booking.getBookingNumber(),
                null,
                null
        );
    }

    private CxSearchHit bagHit(Bag bag, boolean verified) {
        Customer customer = bag.getCustomer();
        Booking booking = bag.getBooking();
        return new CxSearchHit(
                "BAG",
                bag.getId(),
                bag.getCode(),
                customer == null ? bag.getStatus().name() : customer.getFullName(),
                customer == null ? null : maskPhone(customer.getPhone(), verified),
                customer == null ? null : maskEmail(customer.getEmail(), verified),
                customer == null ? null : customer.getId(),
                booking == null ? null : booking.getId(),
                booking == null ? null : booking.getBookingNumber(),
                bag.getId(),
                bag.getCode()
        );
    }

    static String maskPhone(String phone, boolean verified) {
        if (phone == null || phone.isBlank()) {
            return null;
        }
        if (verified) {
            return phone;
        }
        String trimmed = phone.trim();
        if (trimmed.length() <= 4) {
            return "••••";
        }
        return trimmed.substring(0, Math.min(4, trimmed.length() - 4)) + "••••" + trimmed.substring(trimmed.length() - 2);
    }

    static String maskEmail(String email, boolean verified) {
        if (email == null || email.isBlank()) {
            return null;
        }
        if (verified) {
            return email;
        }
        String trimmed = email.trim();
        int at = trimmed.indexOf('@');
        if (at <= 1) {
            return "••••" + (at >= 0 ? trimmed.substring(at) : "");
        }
        return trimmed.charAt(0) + "••••" + trimmed.substring(at);
    }
}
