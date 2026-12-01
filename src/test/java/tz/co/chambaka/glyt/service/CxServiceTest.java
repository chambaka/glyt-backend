package tz.co.chambaka.glyt.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import tz.co.chambaka.glyt.domain.Booking;
import tz.co.chambaka.glyt.domain.Customer;
import tz.co.chambaka.glyt.domain.SupportCase;
import tz.co.chambaka.glyt.domain.UserAccount;
import tz.co.chambaka.glyt.domain.enums.OpsEnums.CaseStatus;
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
import tz.co.chambaka.glyt.web.dto.GlytDtos.SupportCaseCreateRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.SupportCaseDetail;
import tz.co.chambaka.glyt.web.dto.GlytDtos.SupportCasePatchRequest;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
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
    void createCasePersistsOwnerlessOpenCase() {
        SupportCaseDetail view = service.createCase(new SupportCaseCreateRequest(
                null, null, null, "COMPLAINT", "HIGH", "Late delivery", null));

        assertThat(view.caseNumber()).isEqualTo("CX-000001");
        assertThat(view.category()).isEqualTo("COMPLAINT");
        assertThat(view.priority()).isEqualTo("HIGH");
        assertThat(view.status()).isEqualTo("OPEN");
        assertThat(view.ownerId()).isNull();
        verify(staff).require(Role.ADMIN, Role.CX_OFFICER);
        verify(cases).save(any(SupportCase.class));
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
    void maskPhoneAndEmailUntilVerified() {
        assertThat(CxService.maskPhone("+255700000006", false)).isEqualTo("+255••••06");
        assertThat(CxService.maskPhone("+255700000006", true)).isEqualTo("+255700000006");
        assertThat(CxService.maskEmail("sara@golyt.co.tz", false)).isEqualTo("s••••@golyt.co.tz");
        assertThat(CxService.maskEmail("sara@golyt.co.tz", true)).isEqualTo("sara@golyt.co.tz");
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
