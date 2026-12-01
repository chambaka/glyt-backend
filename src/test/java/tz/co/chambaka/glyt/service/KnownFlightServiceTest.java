package tz.co.chambaka.glyt.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import tz.co.chambaka.glyt.domain.KnownFlight;
import tz.co.chambaka.glyt.domain.UserAccount;
import tz.co.chambaka.glyt.domain.enums.FlightCorridor;
import tz.co.chambaka.glyt.domain.enums.Role;
import tz.co.chambaka.glyt.repo.KnownFlightRepository;
import tz.co.chambaka.glyt.security.AuthUser;
import tz.co.chambaka.glyt.support.ServiceTestData;
import tz.co.chambaka.glyt.web.ApiException;
import tz.co.chambaka.glyt.web.dto.GlytDtos.KnownFlightEnsure;
import tz.co.chambaka.glyt.web.dto.GlytDtos.KnownFlightView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.KnownFlightWrite;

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
class KnownFlightServiceTest {

    @Mock StaffContext staff;
    @Mock KnownFlightRepository flights;
    @Mock Journal journal;

    private KnownFlightService service;

    @BeforeEach
    void setUp() {
        service = new KnownFlightService(staff, flights, journal);
    }

    private static KnownFlight flight(long id, FlightCorridor corridor, String code) {
        KnownFlight row = new KnownFlight();
        row.setId(id);
        row.setCorridor(corridor);
        row.setCode(code);
        row.setAirlineCode(code.split(" ")[0]);
        row.setRouteNote("note");
        row.setActive(true);
        row.setSortOrder(10);
        return row;
    }

    private static void api(Runnable action, HttpStatus status, String messagePart) {
        assertThatThrownBy(action::run)
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.status()).isEqualTo(status);
                    assertThat(ex.getMessage()).containsIgnoringCase(messagePart);
                });
    }

    @Test
    void listPublicRequiresCorridorAndReturnsActive() {
        when(flights.findByCorridorAndActiveTrueOrderBySortOrderAscCodeAsc(FlightCorridor.ZNZ))
                .thenReturn(List.of(flight(1, FlightCorridor.ZNZ, "PW 714")));

        List<KnownFlightView> rows = service.listPublic(FlightCorridor.ZNZ);

        assertThat(rows).hasSize(1);
        assertThat(rows.getFirst().code()).isEqualTo("PW 714");
        assertThat(rows.getFirst().label()).isEqualTo("PW 714 — note");
        api(() -> service.listPublic(null), HttpStatus.BAD_REQUEST, "Corridor");
    }

    @Test
    void ensureCreatesWhenMissingForCustomerWithoutAudit() {
        when(staff.principal()).thenReturn(new AuthUser(1L, "a@b.c", "A", Role.CUSTOMER, null, 0, false));
        when(flights.findByCorridorAndCodeIgnoreCase(FlightCorridor.INTERNATIONAL_ARRIVAL, "KQ 999"))
                .thenReturn(Optional.empty());
        when(flights.save(any(KnownFlight.class))).thenAnswer(ServiceTestData.assignId(1L));

        KnownFlightView view = service.ensure(new KnownFlightEnsure("international_arrival", " kq  999 ", "Extra"));

        assertThat(view.code()).isEqualTo("KQ 999");
        ArgumentCaptor<KnownFlight> saved = ArgumentCaptor.forClass(KnownFlight.class);
        verify(flights).save(saved.capture());
        assertThat(saved.getValue().getAirlineCode()).isEqualTo("KQ");
        assertThat(saved.getValue().getSortOrder()).isEqualTo(900);
        verify(journal, never()).audit(any(), any(), any(), any(), any(), any());
    }

    @Test
    void ensureCreatesWhenMissingForStaffWithAudit() {
        when(staff.principal()).thenReturn(new AuthUser(2L, "ops@b.c", "Ops", Role.KIA_OFFICER, "KIA", 0, false));
        when(staff.account()).thenReturn(new UserAccount());
        when(flights.findByCorridorAndCodeIgnoreCase(FlightCorridor.ZNZ, "PW 999"))
                .thenReturn(Optional.empty());
        when(flights.save(any(KnownFlight.class))).thenAnswer(ServiceTestData.assignId(2L));

        service.ensure(new KnownFlightEnsure("ZNZ", "PW 999", null));

        verify(journal).audit(isNull(), any(), eq("OPS"), eq("flight added ZNZ PW 999"), isNull(), eq("PW 999"));
    }

    @Test
    void ensureReturnsExisting() {
        when(staff.principal()).thenReturn(new AuthUser(1L, "a@b.c", "A", Role.KIA_OFFICER, "KIA", 0, false));
        KnownFlight existing = flight(5, FlightCorridor.ZNZ, "PW 714");
        when(flights.findByCorridorAndCodeIgnoreCase(FlightCorridor.ZNZ, "PW 714"))
                .thenReturn(Optional.of(existing));

        KnownFlightView view = service.ensure(new KnownFlightEnsure("ZNZ", "pw 714", null));

        assertThat(view.id()).isEqualTo(5L);
        verify(flights, never()).save(any());
        verify(journal, never()).audit(any(), any(), any(), any(), any(), any());
    }

    @Test
    void createRequiresAdmin() {
        doThrow(new ApiException(HttpStatus.FORBIDDEN, "no")).when(staff).require(Role.ADMIN);
        api(() -> service.create(new KnownFlightWrite("PW 1", "ZNZ", null, null, null, null)),
                HttpStatus.FORBIDDEN, "no");
    }

    @Test
    void createPersistsForAdmin() {
        when(flights.findByCorridorAndCodeIgnoreCase(FlightCorridor.ZNZ, "PW 900"))
                .thenReturn(Optional.empty());
        when(staff.account()).thenReturn(new UserAccount());
        when(flights.save(any(KnownFlight.class))).thenAnswer(ServiceTestData.assignId(1L));

        KnownFlightView view = service.create(new KnownFlightWrite("pw 900", "ZNZ", "Charter", "PW", true, 50));

        assertThat(view.code()).isEqualTo("PW 900");
        ArgumentCaptor<KnownFlight> saved = ArgumentCaptor.forClass(KnownFlight.class);
        verify(flights).save(saved.capture());
        assertThat(saved.getValue().getSortOrder()).isEqualTo(50);
        assertThat(saved.getValue().getRouteNote()).isEqualTo("Charter");
    }

    @Test
    void createRejectsDuplicate() {
        when(flights.findByCorridorAndCodeIgnoreCase(FlightCorridor.ZNZ, "PW 714"))
                .thenReturn(Optional.of(flight(1, FlightCorridor.ZNZ, "PW 714")));
        api(() -> service.create(new KnownFlightWrite("PW 714", "ZNZ", null, null, null, null)),
                HttpStatus.CONFLICT, "already exists");
        verify(flights, never()).save(any());
    }

    @Test
    void listRoutesFilters() {
        KnownFlight row = flight(1, FlightCorridor.ZNZ, "PW 714");
        when(flights.findByCorridorAndActiveTrueOrderBySortOrderAscCodeAsc(FlightCorridor.ZNZ))
                .thenReturn(List.of(row));
        when(flights.findByCorridorOrderBySortOrderAscCodeAsc(FlightCorridor.ZNZ)).thenReturn(List.of(row));
        when(flights.findByActiveTrueOrderByCorridorAscSortOrderAscCodeAsc()).thenReturn(List.of(row));
        when(flights.findAllByOrderByCorridorAscSortOrderAscCodeAsc()).thenReturn(List.of(row));

        assertThat(service.list(FlightCorridor.ZNZ, true)).hasSize(1);
        assertThat(service.list(FlightCorridor.ZNZ, false)).hasSize(1);
        assertThat(service.list(null, true)).hasSize(1);
        assertThat(service.list(null, null)).hasSize(1);
        verify(staff, org.mockito.Mockito.atLeast(4)).requireStaff();
    }

    @Test
    void ensureReactivatesInactiveAndUpdatesRouteNote() {
        when(staff.principal()).thenReturn(new AuthUser(1L, "a@b.c", "A", Role.CUSTOMER, null, 0, false));
        KnownFlight existing = flight(5, FlightCorridor.ZNZ, "PW 714");
        existing.setActive(false);
        when(flights.findByCorridorAndCodeIgnoreCase(FlightCorridor.ZNZ, "PW 714"))
                .thenReturn(Optional.of(existing));

        KnownFlightView view = service.ensure(new KnownFlightEnsure("ZNZ", "pw 714", "Reopened"));

        assertThat(view.active()).isTrue();
        assertThat(existing.getRouteNote()).isEqualTo("Reopened");
        verify(flights).save(existing);
    }

    @Test
    void updateAndDeleteAdminPaths() {
        when(staff.account()).thenReturn(new UserAccount());
        KnownFlight existing = flight(5, FlightCorridor.ZNZ, "PW 714");
        when(flights.findById(5L)).thenReturn(Optional.of(existing));

        KnownFlightView updated = service.update(5L, new KnownFlightWrite(
                null, null, "  ", "  ", false, 20));
        assertThat(updated.active()).isFalse();
        assertThat(existing.getRouteNote()).isNull();
        assertThat(existing.getAirlineCode()).isEqualTo("PW");
        assertThat(existing.getSortOrder()).isEqualTo(20);

        service.delete(5L);
        verify(flights).delete(existing);
        verify(journal).audit(isNull(), any(), eq("OPS"), eq("flight deleted PW 714"), eq("PW 714"), isNull());
    }

    @Test
    void updateAndDeleteNotFound() {
        when(flights.findById(9L)).thenReturn(Optional.empty());
        api(() -> service.update(9L, new KnownFlightWrite(null, null, "x", null, null, null)),
                HttpStatus.NOT_FOUND, "Flight was not found");
        api(() -> service.delete(9L), HttpStatus.NOT_FOUND, "Flight was not found");
    }

    @Test
    void ensureValidatesCorridorAndCode() {
        when(staff.principal()).thenReturn(new AuthUser(1L, "a@b.c", "A", Role.CUSTOMER, null, 0, false));
        api(() -> service.ensure(new KnownFlightEnsure(null, "PW 1", null)), HttpStatus.BAD_REQUEST, "Corridor");
        api(() -> service.ensure(new KnownFlightEnsure("NOPE", "PW 1", null)), HttpStatus.BAD_REQUEST, "INTERNATIONAL_ARRIVAL");
        api(() -> service.ensure(new KnownFlightEnsure("ZNZ", "X", null)), HttpStatus.BAD_REQUEST, "2–16");
    }

    @Test
    void toViewOmitsBlankRouteNote() {
        when(flights.findByCorridorAndActiveTrueOrderBySortOrderAscCodeAsc(FlightCorridor.ZNZ))
                .thenReturn(List.of(flight(1, FlightCorridor.ZNZ, "PW 1")));
        flights.findByCorridorAndActiveTrueOrderBySortOrderAscCodeAsc(FlightCorridor.ZNZ).getFirst().setRouteNote(" ");
        KnownFlight blankNote = flight(2, FlightCorridor.ZNZ, "PW 2");
        blankNote.setRouteNote(null);
        when(flights.findByCorridorAndActiveTrueOrderBySortOrderAscCodeAsc(FlightCorridor.ZNZ))
                .thenReturn(List.of(blankNote));

        assertThat(service.listPublic(FlightCorridor.ZNZ).getFirst().label()).isEqualTo("PW 2");
    }
}
