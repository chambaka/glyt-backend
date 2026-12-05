package tz.co.chambaka.glyt.bootstrap;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tz.co.chambaka.glyt.domain.PricingSettings;
import tz.co.chambaka.glyt.repo.PricingSettingsRepository;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PricingDefaultsMigratorTest {

    @Mock PricingSettingsRepository settings;

    @Test
    void migratesLegacyWholesaleAndBackfillsZeros() {
        PricingSettings row = new PricingSettings();
        row.setWholesaleAmountMinor(7000L);
        row.setRetailAmountMinor(8900L);
        row.setWalkInAmountMinor(0L);
        row.setExcessPerKgMinor(0L);
        when(settings.findAll()).thenReturn(List.of(row));

        new PricingDefaultsMigrator(settings).run();

        ArgumentCaptor<PricingSettings> captor = ArgumentCaptor.forClass(PricingSettings.class);
        verify(settings).save(captor.capture());
        PricingSettings saved = captor.getValue();
        assertThat(saved.getWholesaleAmountMinor()).isEqualTo(7565L);
        assertThat(saved.getWalkInAmountMinor()).isEqualTo(8900L);
        assertThat(saved.getExcessPerKgMinor()).isEqualTo(400L);
    }

    @Test
    void usesFallbackWalkInWhenRetailMissing() {
        PricingSettings row = new PricingSettings();
        row.setWholesaleAmountMinor(8000L);
        row.setRetailAmountMinor(0L);
        row.setWalkInAmountMinor(0L);
        row.setExcessPerKgMinor(400L);
        when(settings.findAll()).thenReturn(List.of(row));

        new PricingDefaultsMigrator(settings).run();

        verify(settings).save(row);
        assertThat(row.getWalkInAmountMinor()).isEqualTo(8900L);
    }

    @Test
    void skipsWhenNothingToMigrate() {
        PricingSettings row = new PricingSettings();
        row.setWholesaleAmountMinor(7565L);
        row.setRetailAmountMinor(8900L);
        row.setWalkInAmountMinor(8900L);
        row.setExcessPerKgMinor(400L);
        when(settings.findAll()).thenReturn(List.of(row));

        new PricingDefaultsMigrator(settings).run();

        verify(settings, never()).save(row);
    }

    @Test
    void noOpWhenSettingsEmpty() {
        when(settings.findAll()).thenReturn(List.of());
        new PricingDefaultsMigrator(settings).run();
        verify(settings, never()).save(org.mockito.ArgumentMatchers.any());
    }
}
