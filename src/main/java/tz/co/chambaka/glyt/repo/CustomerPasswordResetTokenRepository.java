package tz.co.chambaka.glyt.repo;

import org.springframework.data.jpa.repository.JpaRepository;
import tz.co.chambaka.glyt.domain.CustomerPasswordResetToken;

import java.util.Optional;

public interface CustomerPasswordResetTokenRepository extends JpaRepository<CustomerPasswordResetToken, Long> {

    Optional<CustomerPasswordResetToken> findByTokenHash(String tokenHash);

    void deleteByAccountId(Long accountId);
}
