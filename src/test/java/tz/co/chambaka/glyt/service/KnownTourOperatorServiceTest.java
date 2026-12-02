package tz.co.chambaka.glyt.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import tz.co.chambaka.glyt.domain.KnownTourOperator;
import tz.co.chambaka.glyt.domain.UserAccount;
import tz.co.chambaka.glyt.domain.enums.Role;
import tz.co.chambaka.glyt.repo.KnownTourOperatorRepository;
import tz.co.chambaka.glyt.security.AuthUser;
import tz.co.chambaka.glyt.support.ServiceTestData;
import tz.co.chambaka.glyt.web.ApiException;
import tz.co.chambaka.glyt.web.dto.GlytDtos.KnownTourOperatorEnsure;
import tz.co.chambaka.glyt.web.dto.GlytDtos.KnownTourOperatorView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.KnownTourOperatorWrite;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class KnownTourOperatorServiceTest {

    @Mock StaffContext staff;
    @Mock KnownTourOperatorRepository operators;
    @Mock Journal journal;

    private KnownTourOperatorService service;

    @BeforeEach
    void setUp() {
        service = new KnownTourOperatorService(staff, operators, journal);
    }

    private static KnownTourOperator row(long id, String name, String area) {
        KnownTourOperator operator = new KnownTourOperator();
        operator.setId(id);
        operator.setName(name);
        operator.setArea(area);
        operator.setActive(true);
        operator.setSortOrder(10);
        return operator;
    }

    private static void api(Runnable action, HttpStatus status, String messagePart) {
        assertThatThrownBy(action::run)
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.status()).isEqualTo(status);
                    assertThat(ex.getMessage()).containsIgnoringCase(messagePart);
                });
    }

    @Test
    void listPublicReturnsActiveWithLabels() {
        when(operators.findByActiveTrueOrderBySortOrderAscNameAsc())
                .thenReturn(List.of(row(1, "Roy Safaris", "Arusha"), row(2, "Other", null)));

        List<KnownTourOperatorView> rows = service.listPublic();

        assertThat(rows).hasSize(2);
        assertThat(rows.getFirst().label()).isEqualTo("Roy Safaris — Arusha");
        assertThat(rows.get(1).label()).isEqualTo("Other");
    }

    @Test
    void listRespectsActiveFilter() {
        when(operators.findByActiveTrueOrderBySortOrderAscNameAsc())
                .thenReturn(List.of(row(1, "A", "Arusha")));
        when(operators.findAllByOrderBySortOrderAscNameAsc())
                .thenReturn(List.of(row(1, "A", "Arusha"), row(2, "B", null)));

        assertThat(service.list(true)).hasSize(1);
        assertThat(service.list(false)).hasSize(2);
        assertThat(service.list(null)).hasSize(2);
        verify(staff, org.mockito.Mockito.times(3)).requireStaff();
    }

    @Test
    void ensureCreatesWhenMissingForCustomerWithoutAudit() {
        when(staff.principal()).thenReturn(new AuthUser(1L, "a@b.c", "A", Role.CUSTOMER, null, 0, false));
        when(operators.findByNameIgnoreCase("roy safaris")).thenReturn(Optional.empty());
        when(operators.save(any(KnownTourOperator.class))).thenAnswer(ServiceTestData.assignId(1L));

        KnownTourOperatorView view = service.ensure(new KnownTourOperatorEnsure("  roy   safaris ", "Arusha"));

        assertThat(view.name()).isEqualTo("roy safaris");
        ArgumentCaptor<KnownTourOperator> saved = ArgumentCaptor.forClass(KnownTourOperator.class);
        verify(operators).save(saved.capture());
        assertThat(saved.getValue().getArea()).isEqualTo("Arusha");
        assertThat(saved.getValue().getSortOrder()).isEqualTo(900);
        verify(journal, never()).audit(any(), any(), any(), any(), any(), any());
    }

    @Test
    void ensureCreatesWhenMissingForStaffWithAudit() {
        when(staff.principal()).thenReturn(new AuthUser(2L, "ops@b.c", "Ops", Role.KIA_OFFICER, "KIA", 0, false));
        when(staff.account()).thenReturn(new UserAccount());
        when(operators.findByNameIgnoreCase("Leopard Tours")).thenReturn(Optional.empty());
        when(operators.save(any(KnownTourOperator.class))).thenAnswer(ServiceTestData.assignId(2L));

        service.ensure(new KnownTourOperatorEnsure("Leopard Tours", null));

        verify(journal).audit(
                isNull(),
                any(),
                eq("OPS"),
                eq("tour operator added Leopard Tours"),
                isNull(),
                eq("Leopard Tours")
        );
    }

    @Test
    void ensureReturnsExistingActiveWithoutSave() {
        when(staff.principal()).thenReturn(new AuthUser(1L, "a@b.c", "A", Role.CUSTOMER, null, 0, false));
        KnownTourOperator existing = row(5, "Safari Makers Ltd", "Arusha");
        when(operators.findByNameIgnoreCase("safari makers ltd")).thenReturn(Optional.of(existing));

        KnownTourOperatorView view = service.ensure(new KnownTourOperatorEnsure("safari makers ltd", "Arusha"));

        assertThat(view.id()).isEqualTo(5L);
        verify(operators, never()).save(any());
    }

    @Test
    void ensureReactivatesInactiveAndUpdatesArea() {
        when(staff.principal()).thenReturn(new AuthUser(1L, "a@b.c", "A", Role.CUSTOMER, null, 0, false));
        KnownTourOperator existing = row(5, "East Safaris", null);
        existing.setActive(false);
        when(operators.findByNameIgnoreCase("East Safaris")).thenReturn(Optional.of(existing));
        when(operators.save(any(KnownTourOperator.class))).thenAnswer(inv -> inv.getArgument(0));

        KnownTourOperatorView view = service.ensure(new KnownTourOperatorEnsure("East Safaris", " Arusha "));

        assertThat(view.active()).isTrue();
        assertThat(existing.getArea()).isEqualTo("Arusha");
        verify(operators).save(existing);
    }

    @Test
    void ensureRejectsBlankOrTooShortName() {
        when(staff.principal()).thenReturn(new AuthUser(1L, "a@b.c", "A", Role.CUSTOMER, null, 0, false));
        api(() -> service.ensure(new KnownTourOperatorEnsure(" ", null)), HttpStatus.BAD_REQUEST, "required");
        api(() -> service.ensure(new KnownTourOperatorEnsure("A", null)), HttpStatus.BAD_REQUEST, "2–160");
    }

    @Test
    void createRequiresAdmin() {
        doThrow(new ApiException(HttpStatus.FORBIDDEN, "no")).when(staff).require(Role.ADMIN);
        api(() -> service.create(new KnownTourOperatorWrite("X Tours", null, null, null)),
                HttpStatus.FORBIDDEN, "no");
    }
}
