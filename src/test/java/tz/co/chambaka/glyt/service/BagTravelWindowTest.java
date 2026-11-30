package tz.co.chambaka.glyt.service;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import tz.co.chambaka.glyt.domain.Booking;
import tz.co.chambaka.glyt.web.ApiException;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BagTravelWindowTest {

    private static Booking booking(String kia, String travel, String departure) {
        Booking b = new Booking();
        b.setKiaArrivalDate(kia);
        b.setZanzibarTravelDate(travel);
        b.setZanzibarDepartureDate(departure);
        return b;
    }

    @Test
    void applyStayDatesRejectsDepartureTooSoon() {
        Booking b = new Booking();
        assertThatThrownBy(() -> BagTravelWindow.applyStayDates(b, "2026-03-01", "2026-03-02", "2026-03-03"))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.status()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getMessage()).containsIgnoringCase("2 days");
                });
    }

    @Test
    void applyStayDatesRejectsTravelBeforeKia() {
        Booking b = new Booking();
        assertThatThrownBy(() -> BagTravelWindow.applyStayDates(b, "2026-03-05", "2026-03-02", "2026-03-10"))
                .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.status()).isEqualTo(HttpStatus.BAD_REQUEST));
    }

    @Test
    void windowIsDayAfterTravelThroughMinPlus2OrBeforeDeparture() {
        Booking b = booking("2026-03-01", "2026-03-02", "2026-03-10");
        var window = BagTravelWindow.forBooking(b);
        assertThat(window.earliest()).isEqualTo(LocalDate.parse("2026-03-03"));
        assertThat(window.latest()).isEqualTo(LocalDate.parse("2026-03-04"));
        assertThat(window.contains(LocalDate.parse("2026-03-02"))).isFalse();
        assertThat(window.contains(LocalDate.parse("2026-03-03"))).isTrue();
        assertThat(window.contains(LocalDate.parse("2026-03-04"))).isTrue();
        assertThat(window.contains(LocalDate.parse("2026-03-05"))).isFalse();
    }

    @Test
    void shortStayOnlyAllowsDayAfterTravel() {
        Booking b = booking("2026-03-01", "2026-03-02", "2026-03-04");
        var window = BagTravelWindow.forBooking(b);
        assertThat(window.earliest()).isEqualTo(LocalDate.parse("2026-03-03"));
        assertThat(window.latest()).isEqualTo(LocalDate.parse("2026-03-03"));
    }

    @Test
    void assertManifestAllowsRejectsOutsideWindow() {
        Booking b = booking("2026-03-01", "2026-03-02", "2026-03-10");
        BagTravelWindow.assertManifestAllows(b, "BG-1", "2026-03-03");
        assertThatThrownBy(() -> BagTravelWindow.assertManifestAllows(b, "BG-1", "2026-03-02"))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("BG-1");
        assertThatThrownBy(() -> BagTravelWindow.assertManifestAllows(b, "BG-1", "2026-03-05"))
                .isInstanceOf(ApiException.class);
    }
}
