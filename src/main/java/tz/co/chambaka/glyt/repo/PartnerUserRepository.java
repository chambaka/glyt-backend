package tz.co.chambaka.glyt.repo;

import org.springframework.data.jpa.repository.JpaRepository;
import tz.co.chambaka.glyt.domain.PartnerUser;

import java.util.Optional;

public interface PartnerUserRepository extends JpaRepository<PartnerUser, Long> {
    Optional<PartnerUser> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    void deleteByPartnerId(Long partnerId);
}
