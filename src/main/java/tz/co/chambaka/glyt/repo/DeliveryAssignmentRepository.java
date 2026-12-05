package tz.co.chambaka.glyt.repo;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import tz.co.chambaka.glyt.domain.DeliveryAssignment;
import tz.co.chambaka.glyt.domain.DeliveryAssignment.Status;

public interface DeliveryAssignmentRepository extends JpaRepository<DeliveryAssignment, Long> {
    List<DeliveryAssignment> findByDriverIdOrderByUpdatedAtDesc(Long driverId);
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    Optional<DeliveryAssignment> findByBagIdAndStatusIn(Long bagId, Collection<Status> statuses);
    @Query("select a.bag.id from DeliveryAssignment a where a.id = :id")
    Optional<Long> bagIdFor(Long id);
}
