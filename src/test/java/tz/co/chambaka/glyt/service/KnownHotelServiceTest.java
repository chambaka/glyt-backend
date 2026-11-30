package tz.co.chambaka.glyt.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import tz.co.chambaka.glyt.domain.KnownHotel;
import tz.co.chambaka.glyt.domain.UserAccount;
import tz.co.chambaka.glyt.domain.enums.Role;
import tz.co.chambaka.glyt.repo.KnownHotelRepository;
import tz.co.chambaka.glyt.security.AuthUser;
import tz.co.chambaka.glyt.support.ServiceTestData;
import tz.co.chambaka.glyt.web.ApiException;
import tz.co.chambaka.glyt.web.dto.GlytDtos.KnownHotelEnsure;
import tz.co.chambaka.glyt.web.dto.GlytDtos.KnownHotelView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.KnownHotelWrite;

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
class KnownHotelServiceTest {

    @Mock StaffContext staff;
    @Mock KnownHotelRepository hotels;
    @Mock Journal journal;

    private KnownHotelService service;

    @BeforeEach
    void setUp() {
        service = new KnownHotelService(staff, hotels, journal);
    }

    private static KnownHotel hotel(long id, String name, String area) {
        KnownHotel row = new KnownHotel();
        row.setId(id);
        row.setName(name);
        row.setArea(area);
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
    void listPublicReturnsActiveWithLabels() {
        when(hotels.findByActiveTrueOrderBySortOrderAscNameAsc())
                .thenReturn(List.of(hotel(1, "Park Hyatt Zanzibar", "Stone Town"), hotel(2, "Other", null)));

        List<KnownHotelView> rows = service.listPublic();

        assertThat(rows).hasSize(2);
        assertThat(rows.getFirst().label()).isEqualTo("Park Hyatt Zanzibar — Stone Town");
        assertThat(rows.get(1).label()).isEqualTo("Other");
    }

    @Test
    void listRespectsActiveFilter() {
        when(hotels.findByActiveTrueOrderBySortOrderAscNameAsc())
                .thenReturn(List.of(hotel(1, "A", "Stone Town")));
        when(hotels.findAllByOrderBySortOrderAscNameAsc())
                .thenReturn(List.of(hotel(1, "A", "Stone Town"), hotel(2, "B", null)));

        assertThat(service.list(true)).hasSize(1);
        assertThat(service.list(false)).hasSize(2);
        assertThat(service.list(null)).hasSize(2);
        verify(staff, org.mockito.Mockito.times(3)).requireStaff();
    }

    @Test
    void ensureCreatesWhenMissingForCustomerWithoutAudit() {
        when(staff.principal()).thenReturn(new AuthUser(1L, "a@b.c", "A", Role.CUSTOMER, null, 0, false));
        when(hotels.findByNameIgnoreCase("park hyatt zanzibar")).thenReturn(Optional.empty());
        when(hotels.save(any(KnownHotel.class))).thenAnswer(ServiceTestData.assignId(1L));

        KnownHotelView view = service.ensure(new KnownHotelEnsure("  park   hyatt   zanzibar ", "Stone Town"));

        assertThat(view.name()).isEqualTo("park hyatt zanzibar");
        ArgumentCaptor<KnownHotel> saved = ArgumentCaptor.forClass(KnownHotel.class);
        verify(hotels).save(saved.capture());
        assertThat(saved.getValue().getArea()).isEqualTo("Stone Town");
        assertThat(saved.getValue().getSortOrder()).isEqualTo(900);
        verify(journal, never()).audit(any(), any(), any(), any(), any(), any());
    }

    @Test
    void ensureCreatesWhenMissingForStaffWithAudit() {
        when(staff.principal()).thenReturn(new AuthUser(2L, "ops@b.c", "Ops", Role.KIA_OFFICER, "KIA", 0, false));
        when(staff.account()).thenReturn(new UserAccount());
        when(hotels.findByNameIgnoreCase("Zuri Zanzibar")).thenReturn(Optional.empty());
        when(hotels.save(any(KnownHotel.class))).thenAnswer(ServiceTestData.assignId(2L));

        service.ensure(new KnownHotelEnsure("Zuri Zanzibar", null));

        verify(journal).audit(isNull(), any(), eq("OPS"), eq("hotel added Zuri Zanzibar"), isNull(), eq("Zuri Zanzibar"));
    }

    @Test
    void ensureReturnsExistingActiveWithoutSave() {
        when(staff.principal()).thenReturn(new AuthUser(1L, "a@b.c", "A", Role.CUSTOMER, null, 0, false));
        KnownHotel existing = hotel(5, "Serena Hotel Zanzibar", "Stone Town");
        when(hotels.findByNameIgnoreCase("serena hotel zanzibar")).thenReturn(Optional.of(existing));

        KnownHotelView view = service.ensure(new KnownHotelEnsure("serena hotel zanzibar", "Stone Town"));

        assertThat(view.id()).isEqualTo(5L);
        verify(hotels, never()).save(any());
    }

    @Test
    void ensureReactivatesInactiveAndUpdatesArea() {
        when(staff.principal()).thenReturn(new AuthUser(1L, "a@b.c", "A", Role.CUSTOMER, null, 0, false));
        KnownHotel existing = hotel(5, "Nest Boutique Resort", null);
        existing.setActive(false);
        when(hotels.findByNameIgnoreCase("Nest Boutique Resort")).thenReturn(Optional.of(existing));
        when(hotels.save(any(KnownHotel.class))).thenAnswer(inv -> inv.getArgument(0));

        KnownHotelView view = service.ensure(new KnownHotelEnsure("Nest Boutique Resort", " Nungwi "));

        assertThat(view.active()).isTrue();
        assertThat(existing.getArea()).isEqualTo("Nungwi");
        verify(hotels).save(existing);
    }

    @Test
    void ensureRejectsBlankOrTooShortName() {
        when(staff.principal()).thenReturn(new AuthUser(1L, "a@b.c", "A", Role.CUSTOMER, null, 0, false));
        api(() -> service.ensure(new KnownHotelEnsure(" ", null)), HttpStatus.BAD_REQUEST, "required");
        api(() -> service.ensure(new KnownHotelEnsure("A", null)), HttpStatus.BAD_REQUEST, "2–160");
    }

    @Test
    void createRequiresAdmin() {
        doThrow(new ApiException(HttpStatus.FORBIDDEN, "no")).when(staff).require(Role.ADMIN);
        api(() -> service.create(new KnownHotelWrite("X Hotel", null, null, null)),
                HttpStatus.FORBIDDEN, "no");
    }

    @Test
    void createPersistsForAdmin() {
        when(hotels.findByNameIgnoreCase("Baraza Resort & Spa")).thenReturn(Optional.empty());
        when(staff.account()).thenReturn(new UserAccount());
        when(hotels.save(any(KnownHotel.class))).thenAnswer(ServiceTestData.assignId(1L));

        KnownHotelView view = service.create(new KnownHotelWrite("Baraza Resort & Spa", "Bwejuu", true, 50));

        assertThat(view.name()).isEqualTo("Baraza Resort & Spa");
        ArgumentCaptor<KnownHotel> saved = ArgumentCaptor.forClass(KnownHotel.class);
        verify(hotels).save(saved.capture());
        assertThat(saved.getValue().getSortOrder()).isEqualTo(50);
        assertThat(saved.getValue().getArea()).isEqualTo("Bwejuu");
        verify(journal).audit(isNull(), any(), eq("OPS"), eq("hotel created Baraza Resort & Spa"), isNull(), eq("Baraza Resort & Spa"));
    }

    @Test
    void createRejectsDuplicate() {
        when(hotels.findByNameIgnoreCase("Park Hyatt Zanzibar"))
                .thenReturn(Optional.of(hotel(1, "Park Hyatt Zanzibar", "Stone Town")));
        api(() -> service.create(new KnownHotelWrite("Park Hyatt Zanzibar", null, null, null)),
                HttpStatus.CONFLICT, "already exists");
        verify(hotels, never()).save(any());
    }

    @Test
    void updateChangesFields() {
        KnownHotel existing = hotel(3, "Old Name", "Stone Town");
        when(hotels.findById(3L)).thenReturn(Optional.of(existing));
        when(hotels.findByNameIgnoreCase("New Name")).thenReturn(Optional.empty());
        when(staff.account()).thenReturn(new UserAccount());

        KnownHotelView view = service.update(3L, new KnownHotelWrite("New Name", "", false, 20));

        assertThat(view.name()).isEqualTo("New Name");
        assertThat(view.area()).isNull();
        assertThat(view.active()).isFalse();
        assertThat(view.sortOrder()).isEqualTo(20);
        verify(journal).audit(isNull(), any(), eq("OPS"), eq("hotel updated New Name"), isNull(), eq("New Name"));
    }

    @Test
    void updateRejectsMissingAndDuplicateName() {
        api(() -> service.update(99L, new KnownHotelWrite("X", null, null, null)),
                HttpStatus.NOT_FOUND, "not found");

        KnownHotel existing = hotel(3, "Old", null);
        KnownHotel other = hotel(4, "Taken", null);
        when(hotels.findById(3L)).thenReturn(Optional.of(existing));
        when(hotels.findByNameIgnoreCase("Taken")).thenReturn(Optional.of(other));
        api(() -> service.update(3L, new KnownHotelWrite("Taken", null, null, null)),
                HttpStatus.CONFLICT, "already exists");
    }

    @Test
    void deleteRemovesHotel() {
        KnownHotel existing = hotel(8, "Temp Hotel", null);
        when(hotels.findById(8L)).thenReturn(Optional.of(existing));
        when(staff.account()).thenReturn(new UserAccount());

        service.delete(8L);

        verify(hotels).delete(existing);
        verify(journal).audit(isNull(), any(), eq("OPS"), eq("hotel deleted Temp Hotel"), eq("Temp Hotel"), isNull());
    }

    @Test
    void deleteRejectsMissing() {
        when(hotels.findById(8L)).thenReturn(Optional.empty());
        api(() -> service.delete(8L), HttpStatus.NOT_FOUND, "not found");
    }
}
