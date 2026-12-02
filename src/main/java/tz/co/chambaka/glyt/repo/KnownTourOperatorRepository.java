package tz.co.chambaka.glyt.repo;

import org.springframework.data.jpa.repository.JpaRepository;
import tz.co.chambaka.glyt.domain.KnownTourOperator;

import java.util.List;
import java.util.Optional;

public interface KnownTourOperatorRepository extends JpaRepository<KnownTourOperator, Long> {

    Optional<KnownTourOperator> findByNameIgnoreCase(String name);

    List<KnownTourOperator> findByActiveTrueOrderBySortOrderAscNameAsc();

    List<KnownTourOperator> findAllByOrderBySortOrderAscNameAsc();
}
