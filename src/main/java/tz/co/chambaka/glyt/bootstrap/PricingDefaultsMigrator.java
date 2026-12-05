package tz.co.chambaka.glyt.bootstrap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tz.co.chambaka.glyt.domain.PricingSettings;
import tz.co.chambaka.glyt.repo.PricingSettingsRepository;

/**
 * One-time soft migration: old default wholesale USD 70.00 (7000) → BRD USD 75.65 (7565).
 * Also backfills walk-in / excess columns when Hibernate adds them as 0.
 */
@Component
@Order(5)
public class PricingDefaultsMigrator implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(PricingDefaultsMigrator.class);
    private static final long LEGACY_WHOLESALE = 7000L;
    private static final long BRD_WHOLESALE = 7565L;

    private final PricingSettingsRepository settings;

    public PricingDefaultsMigrator(PricingSettingsRepository settings) {
        this.settings = settings;
    }

    @Override
    @Transactional
    public void run(String... args) {
        settings.findAll().stream().findFirst().ifPresent(this::migrate);
    }

    private void migrate(PricingSettings row) {
        boolean changed = false;
        if (row.getWholesaleAmountMinor() == LEGACY_WHOLESALE) {
            row.setWholesaleAmountMinor(BRD_WHOLESALE);
            changed = true;
            log.warn("Migrated pricing wholesale default {} → {} (BRD 15% of retail)", LEGACY_WHOLESALE, BRD_WHOLESALE);
        }
        if (row.getWalkInAmountMinor() <= 0) {
            row.setWalkInAmountMinor(row.getRetailAmountMinor() > 0 ? row.getRetailAmountMinor() : 8900L);
            changed = true;
        }
        if (row.getExcessPerKgMinor() <= 0) {
            row.setExcessPerKgMinor(400L);
            changed = true;
        }
        if (changed) {
            settings.save(row);
        }
    }
}
