package tz.co.chambaka.glyt.bootstrap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tz.co.chambaka.glyt.domain.Partner;
import tz.co.chambaka.glyt.domain.enums.PartnerLicenceStatus;
import tz.co.chambaka.glyt.domain.enums.PartnerStatus;
import tz.co.chambaka.glyt.repo.PartnerRepository;

import java.util.List;

/**
 * One-shot grandfather: when the licence-review feature first deploys, every existing
 * APPROVED partner becomes ACTIVATED with licence APPROVED so booking access is preserved.
 * Skips once any ACTIVATED partner or non-NONE licence status already exists.
 */
@Component
@Order(28)
public class PartnerActivationMigrator implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(PartnerActivationMigrator.class);

    private final PartnerRepository partners;

    public PartnerActivationMigrator(PartnerRepository partners) {
        this.partners = partners;
    }

    @Override
    @Transactional
    public void run(String... args) {
        List<Partner> all = partners.findAll();
        boolean alreadyMigrated = all.stream().anyMatch(partner ->
                partner.getStatus() == PartnerStatus.ACTIVATED
                        || (partner.getLicenceStatus() != null
                        && partner.getLicenceStatus() != PartnerLicenceStatus.NONE));
        if (alreadyMigrated) {
            return;
        }
        List<Partner> legacy = all.stream()
                .filter(partner -> partner.getStatus() == PartnerStatus.APPROVED)
                .toList();
        if (legacy.isEmpty()) {
            return;
        }
        for (Partner partner : legacy) {
            partner.setStatus(PartnerStatus.ACTIVATED);
            partner.setLicenceStatus(PartnerLicenceStatus.APPROVED);
        }
        partners.saveAll(legacy);
        log.warn("Grandfathered {} APPROVED partner(s) to ACTIVATED with licence APPROVED", legacy.size());
    }
}
