package tz.co.chambaka.glyt.repo;

import org.springframework.data.jpa.repository.JpaRepository;
import tz.co.chambaka.glyt.domain.PartnerPasswordResetToken;

import java.util.Optional;

public interface PartnerPasswordResetTokenRepository extends JpaRepository<PartnerPasswordResetToken, Long> {

    Optional<PartnerPasswordResetToken> findByTokenHash(String tokenHash);

    void deleteByPartnerId(Long partnerId);
}
