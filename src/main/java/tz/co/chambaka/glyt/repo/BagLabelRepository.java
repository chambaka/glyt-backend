package tz.co.chambaka.glyt.repo;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import tz.co.chambaka.glyt.domain.BagLabel;
import tz.co.chambaka.glyt.domain.enums.BagLabelStatus;

import java.util.List;
import java.util.Optional;

public interface BagLabelRepository extends JpaRepository<BagLabel, Long> {

    Optional<BagLabel> findByCodeIgnoreCase(String code);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select l from BagLabel l where lower(l.code) = lower(:code)")
    Optional<BagLabel> findByCodeIgnoreCaseForUpdate(@Param("code") String code);

    List<BagLabel> findByBatchIdOrderByCodeAsc(String batchId);

    List<BagLabel> findByStatusOrderByCreatedAtDescCodeAsc(BagLabelStatus status);

    List<BagLabel> findByBatchIdAndStatusOrderByCodeAsc(String batchId, BagLabelStatus status);

    List<BagLabel> findTop100ByOrderByCreatedAtDesc();

    @Query("select max(l.batchId) from BagLabel l where l.batchId like :pattern")
    Optional<String> findMaxBatchIdMatching(@Param("pattern") String pattern);
}
