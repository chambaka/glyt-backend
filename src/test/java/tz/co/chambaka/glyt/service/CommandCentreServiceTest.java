package tz.co.chambaka.glyt.service;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;

class CommandCentreServiceTest {

    private static final ZoneId DAR = ZoneId.of("Africa/Dar_es_Salaam");

    @Test
    void resolvePeriodDefaultsToToday() {
        var window = CommandCentreService.resolvePeriod(null, null, null);
        LocalDate today = LocalDate.now(DAR);
        assertThat(window.periodLabel()).isEqualTo("TODAY");
        assertThat(window.fromDate()).isEqualTo(today);
        assertThat(window.toDateInclusive()).isEqualTo(today);
    }

    @Test
    void resolvePeriodSupportsMtdAndCustom() {
        LocalDate today = LocalDate.now(DAR);
        var mtd = CommandCentreService.resolvePeriod("MTD", null, null);
        assertThat(mtd.periodLabel()).isEqualTo("MTD");
        assertThat(mtd.fromDate()).isEqualTo(today.withDayOfMonth(1));

        var custom = CommandCentreService.resolvePeriod("CUSTOM", "2026-01-01", "2026-01-10");
        assertThat(custom.fromDate()).isEqualTo(LocalDate.of(2026, 1, 1));
        assertThat(custom.toDateInclusive()).isEqualTo(LocalDate.of(2026, 1, 10));
    }
}
