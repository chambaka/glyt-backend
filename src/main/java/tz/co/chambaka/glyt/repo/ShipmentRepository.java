package tz.co.chambaka.glyt.repo;

import org.springframework.data.jpa.repository.JpaRepository;
import tz.co.chambaka.glyt.domain.Shipment;
import tz.co.chambaka.glyt.domain.enums.ShipmentStatus;

import java.util.List;
import java.util.Optional;

public interface ShipmentRepository extends JpaRepository<Shipment, Long> {

    Optional<Shipment> findByCodeIgnoreCase(String code);

    List<Shipment> findAllByOrderByUpdatedAtDesc();

    List<Shipment> findByStatusOrderByUpdatedAtDesc(ShipmentStatus status);
}
