package tz.co.chambaka.glyt.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import tz.co.chambaka.glyt.domain.AmendmentRequest;
import tz.co.chambaka.glyt.domain.Bag;
import tz.co.chambaka.glyt.domain.Booking;
import tz.co.chambaka.glyt.domain.CaseBag;
import tz.co.chambaka.glyt.domain.CaseInteraction;
import tz.co.chambaka.glyt.domain.Customer;
import tz.co.chambaka.glyt.domain.CustomerAccount;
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
import tz.co.chambaka.glyt.support.ServiceTestData;
import tz.co.chambaka.glyt.support.TestFixtures;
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

import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class CxServiceTest {

    @Mock SupportCaseRepository cases;
    @Mock CaseBagRepository caseBags;
    @Mock CaseInteractionRepository interactions;
    @Mock AmendmentRequestRepository amendments;
    @Mock CustomerRepository customers;
    @Mock BookingRepository bookings;
    @Mock BagRepository bags;
    @Mock UserAccountRepository users;
    @Mock CodeGenerator codes;
    @Mock StaffContext staff;
    @Mock Journal journal;

    private CxService service;
    private UserAccount cxOfficer;

    @BeforeEach
    void setUp() {
        service = new CxService(
                cases, caseBags, interactions, amendments, customers, bookings, bags, users, codes, staff, journal);
        cxOfficer = TestFixtures.staff(Role.CX_OFFICER, "KIA");
        cxOfficer.setId(44L);
        when(staff.account()).thenReturn(cxOfficer);
        when(staff.principal()).thenReturn(TestFixtures.authUser(cxOfficer));
        when(codes.next("case", "CX-", 6)).thenReturn("CX-000001");
        when(cases.save(any(SupportCase.class))).thenAnswer(ServiceTestData.assignId(9L));
        when(caseBags.findBySupportCaseId(any())).thenReturn(List.of());
        when(interactions.findBySupportCaseIdOrderByCreatedAtDesc(any())).thenReturn(List.of());
        when(interactions.save(any(CaseInteraction.class))).thenAnswer(ServiceTestData.assignId(70L));
        when(caseBags.save(any(CaseBag.class))).thenAnswer(ServiceTestData.assignId(80L));
    }

    private static void api(Runnable action, HttpStatus status, String message) {
        ApiException ex = ServiceTestData.expectApi(action);
        assertThat(ex.status()).isEqualTo(status);
        assertThat(ex.getMessage()).contains(message);
    }

    @Test
    void createCaseRequiresCxWriter() {
        doThrow(new ApiException(HttpStatus.FORBIDDEN, "You do not have permission for this action."))
                .when(staff).require(Role.ADMIN, Role.CX_OFFICER);

        api(() -> service.createCase(new SupportCaseCreateRequest(
                null, null, null, "COMPLAINT", "HIGH", "Late bag", null)), HttpStatus.FORBIDDEN, "permission");
    }

    @Test
    void listCasesRequiresAccess() {
        doThrow(new ApiException(HttpStatus.FORBIDDEN, "You do not have permission for this action."))
                .when(staff).require(Role.ADMIN, Role.CX_OFFICER, Role.READONLY);
        api(() -> service.listCases("all"), HttpStatus.FORBIDDEN, "permission");
    }

    @Test
    void listCasesRoutesFilters() {
        SupportCase row = openCase();
        when(cases.findAllByOrderByUpdatedAtDesc()).thenReturn(List.of(row));
        when(cases.findByOwnerIdOrderByUpdatedAtDesc(44L)).thenReturn(List.of(row));
        when(cases.findByOwnerIsNullOrderByUpdatedAtDesc()).thenReturn(List.of(row));
        when(cases.findOverdue(any(Instant.class), eq(EnumSet.of(CaseStatus.RESOLVED, CaseStatus.CLOSED))))
                .thenReturn(List.of(row));
        when(cases.findByPriorityAndStatusNotInOrderByUpdatedAtDesc(
                eq(Priority.CRITICAL), eq(EnumSet.of(CaseStatus.RESOLVED, CaseStatus.CLOSED))))
                .thenReturn(List.of(row));

        assertThat(service.listCases(null)).hasSize(1);
        assertThat(service.listCases("  ")).hasSize(1);
        assertThat(service.listCases("mine")).hasSize(1);
        assertThat(service.listCases("unassigned")).hasSize(1);
        assertThat(service.listCases("OVERDUE")).hasSize(1);
        assertThat(service.listCases("critical")).hasSize(1);
        verify(cases).findByOwnerIdOrderByUpdatedAtDesc(44L);
        verify(cases).findByOwnerIsNullOrderByUpdatedAtDesc();
        verify(cases).findOverdue(any(Instant.class), any(Set.class));
        verify(cases).findByPriorityAndStatusNotInOrderByUpdatedAtDesc(eq(Priority.CRITICAL), any(Set.class));
    }

    @Test
    void createCasePersistsOwnerlessOpenCase() {
        SupportCaseDetail view = service.createCase(new SupportCaseCreateRequest(
                null, null, null, "COMPLAINT", "HIGH", "Late delivery", null));

        assertThat(view.caseNumber()).isEqualTo("CX-000001");
        assertThat(view.category()).isEqualTo("COMPLAINT");
        assertThat(view.priority()).isEqualTo("HIGH");
        assertThat(view.status()).isEqualTo("OPEN");
        assertThat(view.ownerId()).isNull();
        assertThat(view.dueAt()).isNotBlank();
        verify(staff).require(Role.ADMIN, Role.CX_OFFICER);
        verify(cases).save(any(SupportCase.class));
        verify(journal).audit(eq(null), eq(cxOfficer), eq("CX"), eq("case opened CX-000001"), eq(null), eq("COMPLAINT"));
    }

    @Test
    void createCaseDefaultsPriorityAndUsesExplicitDue() {
        Instant due = Instant.parse("2026-12-10T12:00:00Z");
        SupportCaseDetail view = service.createCase(new SupportCaseCreateRequest(
                null, null, null, "QUERY", "  ", "Need help", due.toString()));

        assertThat(view.priority()).isEqualTo("NORMAL");
        assertThat(view.dueAt()).isEqualTo(due.toString());
    }

    @Test
    void createCaseLinksCustomerBookingAndBag() {
        Customer customer = ServiceTestData.customer(1L);
        Booking booking = ServiceTestData.booking(3L, customer);
        Bag bag = ServiceTestData.bag(7L, tz.co.chambaka.glyt.domain.enums.BagStatus.RECEIVED_KIA);
        when(bags.findById(7L)).thenReturn(Optional.of(bag));

        SupportCaseDetail view = service.createCase(new SupportCaseCreateRequest(
                1L, 3L, 7L, "LOST", "CRITICAL", "Missing suitcase", null));

        ArgumentCaptor<SupportCase> saved = ArgumentCaptor.forClass(SupportCase.class);
        verify(cases).save(saved.capture());
        assertThat(saved.getValue().getCustomer()).isSameAs(bag.getCustomer());
        assertThat(saved.getValue().getBooking()).isSameAs(bag.getBooking());
        assertThat(view.priority()).isEqualTo("CRITICAL");
        verify(caseBags).save(any(CaseBag.class));
        verify(bookings, never()).findById(any());
        verify(customers, never()).findById(any());
    }

    @Test
    void createCaseUsesBookingThenCustomerWhenNoBag() {
        Customer customer = ServiceTestData.customer(2L);
        Booking booking = ServiceTestData.booking(4L, customer);
        when(bookings.findById(4L)).thenReturn(Optional.of(booking));

        service.createCase(new SupportCaseCreateRequest(99L, 4L, null, "COMPLAINT", null, "Late", null));

        ArgumentCaptor<SupportCase> saved = ArgumentCaptor.forClass(SupportCase.class);
        verify(cases).save(saved.capture());
        assertThat(saved.getValue().getBooking()).isSameAs(booking);
        assertThat(saved.getValue().getCustomer()).isSameAs(customer);
        verify(customers, never()).findById(any());

        when(customers.findById(2L)).thenReturn(Optional.of(customer));
        service.createCase(new SupportCaseCreateRequest(2L, null, null, "COMPLAINT", "NORMAL", "Other", null));
        verify(customers).findById(2L);
    }

    @Test
    void createCaseFailsWhenLinkedEntitiesMissing() {
        when(bags.findById(1L)).thenReturn(Optional.empty());
        api(() -> service.createCase(new SupportCaseCreateRequest(null, null, 1L, "C", "NORMAL", "x", null)),
                HttpStatus.NOT_FOUND, "Bag was not found");

        when(bookings.findById(2L)).thenReturn(Optional.empty());
        api(() -> service.createCase(new SupportCaseCreateRequest(null, 2L, null, "C", "NORMAL", "x", null)),
                HttpStatus.NOT_FOUND, "Booking was not found");

        when(customers.findById(3L)).thenReturn(Optional.empty());
        api(() -> service.createCase(new SupportCaseCreateRequest(3L, null, null, "C", "NORMAL", "x", null)),
                HttpStatus.NOT_FOUND, "Customer was not found");
    }

    @Test
    void openFromSupportTicketCopiesCustomerAndBag() {
        Customer customer = ServiceTestData.customer(1L);
        Bag bag = ServiceTestData.bag(5L, tz.co.chambaka.glyt.domain.enums.BagStatus.RECEIVED_KIA);
        SupportTicket ticket = new SupportTicket();
        ticket.setSubject("Where is my bag?");
        ticket.setBody("Still waiting");
        CustomerAccount account = new CustomerAccount();
        account.setCustomer(customer);
        ticket.setCustomerAccount(account);
        ticket.setBag(bag);

        SupportCase opened = service.openFromSupportTicket(ticket);

        assertThat(opened.getCategory()).isEqualTo("CUSTOMER_TICKET");
        assertThat(opened.getDescription()).contains("Where is my bag?");
        assertThat(opened.getCustomer()).isSameAs(bag.getCustomer());
        assertThat(opened.getBooking()).isSameAs(bag.getBooking());
        assertThat(opened.getDueAt()).isNotNull();
        verify(caseBags).save(any(CaseBag.class));
    }

    @Test
    void openFromSupportTicketWithoutBagUsesAccountCustomer() {
        Customer customer = ServiceTestData.customer(8L);
        SupportTicket ticket = new SupportTicket();
        ticket.setSubject("Help");
        ticket.setBody("Body");
        CustomerAccount account = new CustomerAccount();
        account.setCustomer(customer);
        ticket.setCustomerAccount(account);

        SupportCase opened = service.openFromSupportTicket(ticket);

        assertThat(opened.getCustomer()).isSameAs(customer);
        assertThat(opened.getBooking()).isNull();
        verify(caseBags, never()).save(any());
    }

    @Test
    void getCaseReturnsDetail() {
        SupportCase row = openCase();
        Customer customer = ServiceTestData.customer(1L);
        Booking booking = ServiceTestData.booking(3L, customer);
        row.setCustomer(customer);
        row.setBooking(booking);
        row.setOwner(cxOfficer);
        row.setDueAt(Instant.now().minusSeconds(60));
        Bag bag = ServiceTestData.bag(7L, tz.co.chambaka.glyt.domain.enums.BagStatus.RECEIVED_KIA);
        CaseBag link = new CaseBag();
        link.setBag(bag);
        CaseInteraction note = new CaseInteraction();
        note.setId(1L);
        note.setSupportCase(row);
        note.setOfficer(cxOfficer);
        note.setChannel(InteractionChannel.CALL);
        note.setSummary("Called guest");
        note.setFollowUpAt(Instant.parse("2026-12-02T10:00:00Z"));
        when(caseBags.findBySupportCaseId(9L)).thenReturn(List.of(link));
        when(interactions.findBySupportCaseIdOrderByCreatedAtDesc(9L)).thenReturn(List.of(note));

        SupportCaseDetail view = service.getCase(9L);

        assertThat(view.customerName()).isEqualTo("Jane Traveler");
        assertThat(view.bookingNumber()).isEqualTo("BK-3");
        assertThat(view.ownerName()).isEqualTo(cxOfficer.getFullName());
        assertThat(view.overdue()).isTrue();
        assertThat(view.bagIds()).containsExactly(7L);
        assertThat(view.bagCodes()).containsExactly("GL-7");
        assertThat(view.interactions()).hasSize(1);
        assertThat(view.interactions().getFirst().channel()).isEqualTo("CALL");
        assertThat(view.interactions().getFirst().followUpAt()).isEqualTo("2026-12-02T10:00:00Z");
    }

    @Test
    void getCaseNotFound() {
        when(cases.findById(99L)).thenReturn(Optional.empty());
        api(() -> service.getCase(99L), HttpStatus.NOT_FOUND, "Support case was not found");
    }

    @Test
    void assignMovesOpenCaseToAssigned() {
        SupportCase row = openCase();
        UserAccount owner = TestFixtures.staff(Role.CX_OFFICER, "KIA");
        owner.setId(55L);
        when(users.findById(55L)).thenReturn(Optional.of(owner));

        SupportCaseDetail view = service.patchCase(9L, new SupportCasePatchRequest(55L, null, null, null));

        assertThat(row.getOwner()).isSameAs(owner);
        assertThat(row.getStatus()).isEqualTo(CaseStatus.ASSIGNED);
        assertThat(view.ownerId()).isEqualTo(55L);
        assertThat(view.status()).isEqualTo("ASSIGNED");
    }

    @Test
    void patchUnassignsAndReopensAssignedCase() {
        SupportCase row = openCase();
        row.setStatus(CaseStatus.ASSIGNED);
        row.setOwner(cxOfficer);

        SupportCaseDetail view = service.patchCase(9L, new SupportCasePatchRequest(0L, null, "HIGH", "note only"));

        assertThat(row.getOwner()).isNull();
        assertThat(row.getStatus()).isEqualTo(CaseStatus.OPEN);
        assertThat(row.getPriority()).isEqualTo(Priority.HIGH);
        assertThat(row.getResolutionNotes()).isEqualTo("note only");
        assertThat(view.priority()).isEqualTo("HIGH");
    }

    @Test
    void patchResolvesCaseAndClearsResolvedOnReopenStatus() {
        SupportCase row = openCase();
        SupportCaseDetail resolved = service.patchCase(9L, new SupportCasePatchRequest(
                null, "RESOLVED", null, "Delivered late"));

        assertThat(row.getStatus()).isEqualTo(CaseStatus.RESOLVED);
        assertThat(row.getResolvedAt()).isNotNull();
        assertThat(row.getResolutionNotes()).isEqualTo("Delivered late");
        assertThat(resolved.resolvedAt()).isNotBlank();

        SupportCaseDetail reopened = service.patchCase(9L, new SupportCasePatchRequest(
                null, "IN_PROGRESS", null, null));
        assertThat(row.getResolvedAt()).isNull();
        assertThat(reopened.status()).isEqualTo("IN_PROGRESS");
    }

    @Test
    void patchOwnerMissingFails() {
        openCase();
        when(users.findById(77L)).thenReturn(Optional.empty());
        api(() -> service.patchCase(9L, new SupportCasePatchRequest(77L, null, null, null)),
                HttpStatus.BAD_REQUEST, "Owner was not found");
    }

    @Test
    void addInteractionMovesCaseInProgressAndSetsOwner() {
        SupportCase row = openCase();

        CaseInteractionView view = service.addInteraction(9L, new CaseInteractionRequest(
                "WHATSAPP", "Pinged guest", "2026-12-05T08:00:00Z"));

        assertThat(view.channel()).isEqualTo("WHATSAPP");
        assertThat(view.summary()).isEqualTo("Pinged guest");
        assertThat(view.followUpAt()).isEqualTo("2026-12-05T08:00:00Z");
        assertThat(row.getStatus()).isEqualTo(CaseStatus.IN_PROGRESS);
        assertThat(row.getOwner()).isSameAs(cxOfficer);
        verify(cases).save(row);
    }

    @Test
    void addInteractionKeepsExistingOwnerOnAssignedCase() {
        SupportCase row = openCase();
        UserAccount owner = TestFixtures.staff(Role.CX_OFFICER, "ZNZ");
        owner.setId(66L);
        row.setOwner(owner);
        row.setStatus(CaseStatus.ASSIGNED);

        service.addInteraction(9L, new CaseInteractionRequest("EMAIL", "Followed up", null));

        assertThat(row.getOwner()).isSameAs(owner);
        assertThat(row.getStatus()).isEqualTo(CaseStatus.IN_PROGRESS);
    }

    @Test
    void addInteractionRejectsClosedCase() {
        SupportCase row = openCase();
        row.setStatus(CaseStatus.CLOSED);
        api(() -> service.addInteraction(9L, new CaseInteractionRequest("CALL", "Nope", null)),
                HttpStatus.BAD_REQUEST, "Reopen the case");
    }

    @Test
    void reopenClosedCase() {
        SupportCase row = openCase();
        row.setStatus(CaseStatus.CLOSED);
        row.setResolvedAt(Instant.now());

        SupportCaseDetail view = service.reopen(9L);

        assertThat(view.status()).isEqualTo("IN_PROGRESS");
        assertThat(row.getResolvedAt()).isNull();
        verify(journal).audit(eq(null), eq(cxOfficer), eq("CX"), eq("case reopened CX-000001"),
                eq("CLOSED"), eq("IN_PROGRESS"));
    }

    @Test
    void reopenRejectsOpenCase() {
        openCase();
        api(() -> service.reopen(9L), HttpStatus.BAD_REQUEST, "Only resolved or closed");
    }

    @Test
    void searchReturnsEmptyForBlankAndBuildsHits() {
        assertThat(service.search("  ", false)).isEmpty();
        assertThat(service.search(null, true)).isEmpty();

        Customer customer = ServiceTestData.customer(1L);
        Booking booking = ServiceTestData.booking(3L, customer);
        Bag bag = ServiceTestData.bag(7L, tz.co.chambaka.glyt.domain.enums.BagStatus.RECEIVED_KIA);
        when(bookings.findByBookingNumberIgnoreCase("BK-3")).thenReturn(Optional.of(booking));
        when(bags.findByCodeIgnoreCase("GL-7")).thenReturn(Optional.of(bag));
        when(customers.search(eq("%jane%"), any(Pageable.class))).thenReturn(List.of(customer));
        when(bags.search(eq("%jane%"), any(Pageable.class))).thenReturn(List.of(bag));

        List<CxSearchHit> exact = service.search("BK-3", true);
        assertThat(exact).extracting(CxSearchHit::type).contains("BOOKING");
        assertThat(exact.getFirst().phone()).isEqualTo("+255712000111");

        List<CxSearchHit> masked = service.search("jane", false);
        assertThat(masked).extracting(CxSearchHit::type).contains("CUSTOMER", "BAG", "BOOKING");
        assertThat(masked.stream().filter(h -> "CUSTOMER".equals(h.type())).findFirst().orElseThrow().phone())
                .contains("••••");
    }

    @Test
    void searchMasksNullContactsAndHandlesBagWithoutRelations() {
        Customer lonely = ServiceTestData.customer(2L);
        lonely.setPhone(null);
        lonely.setEmail("  ");
        Bag orphan = ServiceTestData.bag(9L, tz.co.chambaka.glyt.domain.enums.BagStatus.RECEIVED_KIA);
        orphan.setCustomer(null);
        orphan.setBooking(null);
        when(bookings.findByBookingNumberIgnoreCase("x")).thenReturn(Optional.empty());
        when(bags.findByCodeIgnoreCase("x")).thenReturn(Optional.empty());
        when(customers.search(any(), any(Pageable.class))).thenReturn(List.of(lonely));
        when(bags.search(any(), any(Pageable.class))).thenReturn(List.of(orphan));

        List<CxSearchHit> hits = service.search("x", false);
        assertThat(hits).hasSize(2);
        assertThat(hits.stream().filter(h -> "CUSTOMER".equals(h.type())).findFirst().orElseThrow().phone()).isNull();
        assertThat(hits.stream().filter(h -> "BAG".equals(h.type())).findFirst().orElseThrow().secondary())
                .isEqualTo(orphan.getStatus().name());
    }

    @Test
    void decideAmendmentRejectsCx() {
        doThrow(new ApiException(HttpStatus.FORBIDDEN, "You do not have permission for this action."))
                .when(staff).require(Role.ADMIN, Role.ZNZ_OFFICER, Role.FINANCE_OFFICER);

        api(() -> service.decideAmendment(1L, new AmendmentDecideRequest(true, "ok")),
                HttpStatus.FORBIDDEN, "permission");
    }

    @Test
    void createAmendmentAllowedForCx() {
        Customer customer = ServiceTestData.customer(1L);
        Booking booking = ServiceTestData.booking(3L, customer);
        when(bookings.findById(3L)).thenReturn(Optional.of(booking));
        when(amendments.save(any())).thenAnswer(ServiceTestData.assignId(12L));

        var view = service.createAmendment(new AmendmentCreateRequest(3L, "Change hotel to Park Hyatt"));

        assertThat(view.bookingId()).isEqualTo(3L);
        assertThat(view.status()).isEqualTo("PENDING");
        verify(staff).require(Role.ADMIN, Role.CX_OFFICER);
    }

    @Test
    void createAmendmentValidatesBooking() {
        api(() -> service.createAmendment(new AmendmentCreateRequest(null, "x")),
                HttpStatus.BAD_REQUEST, "Booking is required");
        when(bookings.findById(9L)).thenReturn(Optional.empty());
        api(() -> service.createAmendment(new AmendmentCreateRequest(9L, "x")),
                HttpStatus.NOT_FOUND, "Booking was not found");
    }

    @Test
    void pendingAmendmentsMapsRows() {
        Customer customer = ServiceTestData.customer(1L);
        Booking booking = ServiceTestData.booking(3L, customer);
        AmendmentRequest row = new AmendmentRequest();
        row.setId(12L);
        row.setBooking(booking);
        row.setRequestedChange("Hotel change");
        row.setStatus(AmendmentStatus.PENDING);
        row.setRequestedBy(cxOfficer);
        when(amendments.findByStatusOrderByCreatedAtAsc(AmendmentStatus.PENDING)).thenReturn(List.of(row));

        List<AmendmentRequestView> views = service.pendingAmendments();
        assertThat(views).hasSize(1);
        assertThat(views.getFirst().requestedBy()).isEqualTo(cxOfficer.getFullName());
        assertThat(views.getFirst().decidedBy()).isNull();
    }

    @Test
    void decideAmendmentApprovesAndRejects() {
        Customer customer = ServiceTestData.customer(1L);
        Booking booking = ServiceTestData.booking(3L, customer);
        booking.setIntakeHoldReason("WAIT");
        AmendmentRequest pending = new AmendmentRequest();
        pending.setId(12L);
        pending.setBooking(booking);
        pending.setRequestedChange("Hotel");
        pending.setStatus(AmendmentStatus.PENDING);
        pending.setRequestedBy(cxOfficer);
        when(amendments.findById(12L)).thenReturn(Optional.of(pending));
        when(amendments.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        AmendmentRequestView approved = service.decideAmendment(12L, new AmendmentDecideRequest(true, "ok"));
        assertThat(approved.status()).isEqualTo("APPROVED");
        assertThat(booking.isAmendmentApproved()).isTrue();
        assertThat(booking.getIntakeHoldReason()).isNull();
        verify(bookings).save(booking);

        pending.setStatus(AmendmentStatus.PENDING);
        AmendmentRequestView rejected = service.decideAmendment(12L, new AmendmentDecideRequest(false, "no"));
        assertThat(rejected.status()).isEqualTo("REJECTED");
        assertThat(rejected.decisionNotes()).isEqualTo("no");
    }

    @Test
    void decideAmendmentValidatesState() {
        when(amendments.findById(1L)).thenReturn(Optional.empty());
        api(() -> service.decideAmendment(1L, new AmendmentDecideRequest(true, null)),
                HttpStatus.NOT_FOUND, "Amendment request was not found");

        AmendmentRequest decided = new AmendmentRequest();
        decided.setStatus(AmendmentStatus.APPROVED);
        when(amendments.findById(2L)).thenReturn(Optional.of(decided));
        api(() -> service.decideAmendment(2L, new AmendmentDecideRequest(false, null)),
                HttpStatus.BAD_REQUEST, "already been decided");
    }

    @Test
    void maskPhoneAndEmailUntilVerified() {
        assertThat(CxService.maskPhone("+255700000006", false)).isEqualTo("+255••••06");
        assertThat(CxService.maskPhone("+255700000006", true)).isEqualTo("+255700000006");
        assertThat(CxService.maskPhone(null, false)).isNull();
        assertThat(CxService.maskPhone("  ", false)).isNull();
        assertThat(CxService.maskPhone("1234", false)).isEqualTo("••••");
        assertThat(CxService.maskEmail("sara@golyt.co.tz", false)).isEqualTo("s••••@golyt.co.tz");
        assertThat(CxService.maskEmail("sara@golyt.co.tz", true)).isEqualTo("sara@golyt.co.tz");
        assertThat(CxService.maskEmail(null, false)).isNull();
        assertThat(CxService.maskEmail(" ", true)).isNull();
        assertThat(CxService.maskEmail("a@x.com", false)).isEqualTo("••••@x.com");
        assertThat(CxService.maskEmail("nodomain", false)).isEqualTo("••••");
    }

    @Test
    void listSummaryMarksOverdueClosedAsFalse() {
        SupportCase row = openCase();
        row.setStatus(CaseStatus.RESOLVED);
        row.setDueAt(Instant.now().minusSeconds(120));
        row.setResolvedAt(Instant.now());
        when(cases.findAllByOrderByUpdatedAtDesc()).thenReturn(List.of(row));

        SupportCaseSummary summary = service.listCases("all").getFirst();
        assertThat(summary.overdue()).isFalse();
        assertThat(summary.resolvedAt()).isNotBlank();
    }

    private SupportCase openCase() {
        SupportCase row = new SupportCase();
        row.setId(9L);
        row.setCaseNumber("CX-000001");
        row.setCategory("COMPLAINT");
        row.setPriority(Priority.NORMAL);
        row.setStatus(CaseStatus.OPEN);
        row.setDescription("Late bag");
        when(cases.findById(9L)).thenReturn(Optional.of(row));
        return row;
    }
}
