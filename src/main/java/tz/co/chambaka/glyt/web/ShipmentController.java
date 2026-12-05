package tz.co.chambaka.glyt.web;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import tz.co.chambaka.glyt.service.PhotoService;
import tz.co.chambaka.glyt.service.ShipmentService;
import tz.co.chambaka.glyt.web.dto.GlytDtos.CreateShipmentRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.ShipmentDocumentView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.ShipmentView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.UpdateShipmentSettlementRequest;

import java.util.List;

@RestController
@RequestMapping("/api/v1/shipments")
public class ShipmentController {

    private final ShipmentService shipments;

    public ShipmentController(ShipmentService shipments) {
        this.shipments = shipments;
    }

    @GetMapping
    public List<ShipmentView> list(@RequestParam(required = false) String status) {
        return shipments.list(status);
    }

    @PostMapping
    public ShipmentView create(@RequestBody CreateShipmentRequest request) {
        return shipments.create(request);
    }

    @GetMapping("/{id}")
    public ShipmentView detail(@PathVariable Long id) {
        return shipments.detail(id);
    }

    @PostMapping("/{id}/submit")
    public ShipmentView submit(@PathVariable Long id) {
        return shipments.submit(id);
    }

    @PostMapping(value = "/{id}/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ShipmentDocumentView upload(
            @PathVariable Long id,
            @RequestParam String documentType,
            @RequestPart("file") MultipartFile file
    ) {
        return shipments.uploadDocument(id, documentType, file);
    }

    @PatchMapping("/{id}/settlement")
    public ShipmentView updateSettlement(
            @PathVariable Long id,
            @RequestBody UpdateShipmentSettlementRequest request
    ) {
        return shipments.updateSettlementDetails(id, request);
    }

    @PostMapping("/{id}/payment-completed")
    public ShipmentView paymentCompleted(@PathVariable Long id) {
        return shipments.markPaymentCompleted(id);
    }

    @GetMapping("/documents/{documentId}/file")
    public ResponseEntity<byte[]> download(@PathVariable Long documentId) {
        PhotoService.StoredFile file = shipments.loadDocument(documentId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.contentType()))
                .body(file.bytes());
    }
}
