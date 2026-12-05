package tz.co.chambaka.glyt.repo;

import org.springframework.data.jpa.repository.JpaRepository;
import tz.co.chambaka.glyt.domain.UserAccount;

import java.util.Optional;

public interface UserAccountRepository extends JpaRepository<UserAccount, Long> {
    java.util.List<UserAccount> findByRoleAndActiveTrueOrderByFullName(tz.co.chambaka.glyt.domain.enums.Role role);

    Optional<UserAccount> findByEmailIgnoreCase(String email);

    boolean existsByLocationId(Long locationId);

    long countByLocationId(Long locationId);
}
