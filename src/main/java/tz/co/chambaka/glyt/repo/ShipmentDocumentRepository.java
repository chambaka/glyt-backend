package tz.co.chambaka.glyt.repo;

import org.springframework.data.jpa.repository.JpaRepository;
import tz.co.chambaka.glyt.domain.ShipmentDocument;
import tz.co.chambaka.glyt.domain.enums.ShipmentDocumentType;

import java.util.List;
import java.util.Optional;

public interface ShipmentDocumentRepository extends JpaRepository<ShipmentDocument, Long> {

    List<ShipmentDocument> findByShipmentIdOrderByUploadedAtAsc(Long shipmentId);

    Optional<ShipmentDocument> findByShipmentIdAndDocumentType(Long shipmentId, ShipmentDocumentType documentType);

    boolean existsByShipmentIdAndDocumentType(Long shipmentId, ShipmentDocumentType documentType);

    long countByShipmentId(Long shipmentId);
}
