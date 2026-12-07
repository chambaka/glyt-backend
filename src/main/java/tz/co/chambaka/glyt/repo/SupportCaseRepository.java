package tz.co.chambaka.glyt.repo;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import tz.co.chambaka.glyt.domain.SupportCase;
import tz.co.chambaka.glyt.domain.enums.OpsEnums.CaseStatus;
import tz.co.chambaka.glyt.domain.enums.OpsEnums.Priority;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface SupportCaseRepository extends JpaRepository<SupportCase, Long> {
    List<SupportCase> findAllByOrderByUpdatedAtDesc();

    List<SupportCase> findByOwnerIdOrderByUpdatedAtDesc(Long ownerId);

    List<SupportCase> findByOwnerIsNullOrderByUpdatedAtDesc();

    List<SupportCase> findByPriorityAndStatusNotInOrderByUpdatedAtDesc(Priority priority, Collection<CaseStatus> statuses);

    @Query("""
            select c from SupportCase c
            where c.dueAt is not null
              and c.dueAt < :now
              and c.status not in :closed
            order by c.dueAt asc
            """)
    List<SupportCase> findOverdue(@Param("now") Instant now, @Param("closed") Collection<CaseStatus> closed);

    Optional<SupportCase> findByCaseNumberIgnoreCase(String caseNumber);

    List<SupportCase> findByCategoryIgnoreCaseOrderByUpdatedAtDesc(String category);
}
