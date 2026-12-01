package tz.co.chambaka.glyt.repo;

import org.springframework.data.jpa.repository.JpaRepository;
import tz.co.chambaka.glyt.domain.AmendmentRequest;
import tz.co.chambaka.glyt.domain.enums.OpsEnums.AmendmentStatus;

import java.util.List;

public interface AmendmentRequestRepository extends JpaRepository<AmendmentRequest, Long> {
    List<AmendmentRequest> findByStatusOrderByCreatedAtAsc(AmendmentStatus status);
}
