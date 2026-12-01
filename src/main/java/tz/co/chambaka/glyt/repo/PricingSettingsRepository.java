package tz.co.chambaka.glyt.repo;

import org.springframework.data.jpa.repository.JpaRepository;
import tz.co.chambaka.glyt.domain.PricingSettings;

public interface PricingSettingsRepository extends JpaRepository<PricingSettings, Long> {
}
