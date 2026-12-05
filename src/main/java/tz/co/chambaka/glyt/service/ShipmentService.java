package tz.co.chambaka.glyt.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import tz.co.chambaka.glyt.domain.Bag;
import tz.co.chambaka.glyt.domain.Shipment;
import tz.co.chambaka.glyt.domain.ShipmentDocument;
import tz.co.chambaka.glyt.domain.UserAccount;
import tz.co.chambaka.glyt.domain.enums.BagStatus;
import tz.co.chambaka.glyt.domain.enums.Role;
import tz.co.chambaka.glyt.domain.enums.ShipmentDocumentType;
import tz.co.chambaka.glyt.domain.enums.ShipmentStatus;
import tz.co.chambaka.glyt.repo.BagRepository;
import tz.co.chambaka.glyt.repo.ShipmentDocumentRepository;
import tz.co.chambaka.glyt.repo.ShipmentRepository;
import tz.co.chambaka.glyt.repo.UserAccountRepository;
import tz.co.chambaka.glyt.storage.ObjectStore;
import tz.co.chambaka.glyt.web.ApiException;
import tz.co.chambaka.glyt.web.dto.GlytDtos.CreateShipmentRequest;
import tz.co.chambaka.glyt.web.dto.GlytDtos.ShipmentBagBrief;
import tz.co.chambaka.glyt.web.dto.GlytDtos.ShipmentDocumentView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.ShipmentView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.UpdateShipmentSettlementRequest;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class ShipmentService {

    private static final Set<ShipmentDocumentType> REQUIRED_DOCS = EnumSet.of(
            ShipmentDocumentType.INVOICE,
            ShipmentDocumentType.AWB,
            ShipmentDocumentType.PAYMENT_PROOF,
            ShipmentDocumentType.AIRLINE_PAYMENT_RECEIPT
    );

    private final ShipmentRepository shipments;
    private final ShipmentDocumentRepository documents;
    private final BagRepository bags;
    private final UserAccountRepository users;
    private final StaffContext staff;
    private final CodeGenerator codes;
    private final ObjectStore objects;
    private final NotificationService notifications;
    private final Journal journal;

    public ShipmentService(
            ShipmentRepository shipments,
            ShipmentDocumentRepository documents,
            BagRepository bags,
            UserAccountRepository users,
            StaffContext staff,
            CodeGenerator codes,
            ObjectStore objects,
            NotificationService notifications,
            Journal journal
    ) {
        this.shipments = shipments;
        this.documents = documents;
        this.bags = bags;
        this.users = users;
        this.staff = staff;
        this.codes = codes;
        this.objects = objects;
        this.notifications = notifications;
        this.journal = journal;
    }

    @Transactional(readOnly = true)
    public List<ShipmentView> list(String status) {
        staff.requireStaff();
        List<Shipment> rows;
        if (status == null || status.isBlank()) {
            rows = shipments.findAllByOrderByUpdatedAtDesc();
        } else {
            rows = shipments.findByStatusOrderByUpdatedAtDesc(Texts.parse(ShipmentStatus.class, status, "Shipment status"));
        }
        return rows.stream().map(this::toView).toList();
    }

    @Transactional(readOnly = true)
    public ShipmentView detail(Long id) {
        staff.requireStaff();
        return toView(load(id));
    }

    @Transactional
    public ShipmentView create(CreateShipmentRequest request) {
        staff.require(Role.ADMIN, Role.KIA_OFFICER);
        UserAccount actor = staff.account();
        List<Long> bagIds = request.bagIds() == null ? List.of() : request.bagIds();
        if (bagIds.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Select at least one sealed bag for the shipment.");
        }
        List<Bag> selected = new ArrayList<>();
        for (Long bagId : bagIds) {
            Bag bag = bags.findById(bagId)
                    .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Bag was not found."));
            if (bag.getStatus() != BagStatus.SEALED && bag.getStatus() != BagStatus.RECEIVED_KIA) {
                throw new ApiException(HttpStatus.BAD_REQUEST,
                        bag.getCode() + " must be received or sealed before it can join a shipment.");
            }
            if (bag.getShipment() != null) {
                throw new ApiException(HttpStatus.BAD_REQUEST,
                        bag.getCode() + " is already on shipment " + bag.getShipment().getCode() + ".");
            }
            selected.add(bag);
        }
        Shipment shipment = new Shipment();
        shipment.setCode(codes.next("shipment", "SHP-", 5));
        shipment.setStatus(ShipmentStatus.DRAFT);
        shipment.setCreatedBy(actor);
        shipment.setNotes(request.notes() == null || request.notes().isBlank() ? null : request.notes().trim());
        shipment.setBooking(selected.getFirst().getBooking());
        refreshTotals(shipment, selected);
        shipments.save(shipment);
        for (Bag bag : selected) {
            bag.setShipment(shipment);
        }
        journal.audit(null, actor, "KIA", "shipment created " + shipment.getCode(),
                null, shipment.getCode() + " bags=" + shipment.getBagCount());
        return toView(shipment);
    }

    @Transactional
    public ShipmentView submit(Long id) {
        staff.require(Role.ADMIN, Role.KIA_OFFICER);
        UserAccount actor = staff.account();
        Shipment shipment = load(id);
        if (shipment.getStatus() != ShipmentStatus.DRAFT) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Only a draft shipment can be submitted to Finance.");
        }
        List<Bag> linked = bags.findByShipmentId(id);
        if (linked.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Add at least one bag before submitting.");
        }
        refreshTotals(shipment, linked);
        shipment.setStatus(ShipmentStatus.SUBMITTED);
        shipment.setSubmittedAt(Instant.now());
        journal.audit(null, actor, "KIA", "shipment submitted " + shipment.getCode(),
                ShipmentStatus.DRAFT.name(), ShipmentStatus.SUBMITTED.name());
        notifyFinance("SHIPMENT_SUBMITTED", shipment,
                "{\"shipmentCode\":\"" + shipment.getCode() + "\",\"bagCount\":" + shipment.getBagCount()
                        + ",\"totalWeightKg\":" + shipment.getTotalWeightKg() + "}");
        return toView(shipment);
    }

    @Transactional
    public ShipmentDocumentView uploadDocument(Long id, String documentTypeRaw, MultipartFile file) {
        staff.require(Role.ADMIN, Role.FINANCE_OFFICER);
        UserAccount actor = staff.account();
        Shipment shipment = load(id);
        if (shipment.getStatus() != ShipmentStatus.SUBMITTED && shipment.getStatus() != ShipmentStatus.PAYMENT_COMPLETED) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Documents can be uploaded after the shipment is submitted.");
        }
        if (file == null || file.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "A document file is required.");
        }
        ShipmentDocumentType type = Texts.parse(ShipmentDocumentType.class, documentTypeRaw, "Document type");
        String contentType = file.getContentType() == null ? "" : file.getContentType().toLowerCase(Locale.ROOT);
        String ext = extensionFor(contentType, file.getOriginalFilename());
        String key = "shipments/" + shipment.getCode() + "/" + type.name().toLowerCase(Locale.ROOT)
                + "-" + UUID.randomUUID() + "." + ext;
        try {
            objects.put(key, file.getBytes(), contentType.isBlank() ? "application/octet-stream" : contentType);
        } catch (IOException ex) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "The document could not be saved.");
        }
        ShipmentDocument doc = documents.findByShipmentIdAndDocumentType(id, type).orElseGet(ShipmentDocument::new);
        doc.setShipment(shipment);
        doc.setDocumentType(type);
        doc.setFilePath(key);
        doc.setContentType(contentType.isBlank() ? "application/octet-stream" : contentType);
        String original = file.getOriginalFilename();
        doc.setOriginalFilename(original == null || original.isBlank() ? type.name().toLowerCase(Locale.ROOT) + "." + ext : original);
        doc.setUploadedBy(actor);
        doc.setUploadedAt(Instant.now());
        documents.save(doc);
        journal.audit(null, actor, "FINANCE", "uploaded " + type.name() + " for " + shipment.getCode(),
                null, doc.getOriginalFilename());
        return toDocView(doc);
    }

    @Transactional
    public ShipmentView updateSettlementDetails(Long id, UpdateShipmentSettlementRequest request) {
        staff.require(Role.ADMIN, Role.FINANCE_OFFICER);
        UserAccount actor = staff.account();
        Shipment shipment = load(id);
        if (shipment.getStatus() != ShipmentStatus.SUBMITTED
                && shipment.getStatus() != ShipmentStatus.PAYMENT_COMPLETED) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Settlement details can be updated after the shipment is submitted.");
        }
        if (request.supplierAmountMinor() != null && request.supplierAmountMinor() < 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Supplier amount cannot be negative.");
        }
        shipment.setSupplierAmountMinor(request.supplierAmountMinor());
        shipment.setSupplierCurrency(normalizeCurrency(request.supplierCurrency()));
        shipment.setInvoiceNumber(Texts.optional(request.invoiceNumber()));
        shipment.setAwbNumber(Texts.optional(request.awbNumber()));
        shipment.setPaymentReference(Texts.optional(request.paymentReference()));
        journal.audit(null, actor, "FINANCE", "settlement details updated " + shipment.getCode(),
                null, shipment.getInvoiceNumber());
        return toView(shipment);
    }

    @Transactional
    public ShipmentView markPaymentCompleted(Long id) {
        staff.require(Role.ADMIN, Role.FINANCE_OFFICER);
        UserAccount actor = staff.account();
        Shipment shipment = load(id);
        if (shipment.getStatus() != ShipmentStatus.SUBMITTED) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Only a submitted shipment can be marked Payment Completed.");
        }
        List<String> missing = missingDocs(id);
        if (!missing.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Upload all required documents before Payment Completed: " + String.join(", ", missing) + ".");
        }
        shipment.setStatus(ShipmentStatus.PAYMENT_COMPLETED);
        shipment.setPaymentCompletedAt(Instant.now());
        shipment.setPaymentCompletedBy(actor);
        journal.audit(null, actor, "FINANCE", "payment completed " + shipment.getCode(),
                ShipmentStatus.SUBMITTED.name(), ShipmentStatus.PAYMENT_COMPLETED.name());
        notifyKia("SHIPMENT_PAYMENT_COMPLETED", shipment,
                "{\"shipmentCode\":\"" + shipment.getCode() + "\"}");
        return toView(shipment);
    }

    @Transactional
    public void assertBagsPaidForDispatch(List<Bag> bagsOnManifest) {
        for (Bag bag : bagsOnManifest) {
            Shipment shipment = bag.getShipment();
            if (shipment == null) {
                throw new ApiException(HttpStatus.BAD_REQUEST,
                        bag.getCode() + " has no Finance shipment. Submit a booking request and complete payment first.");
            }
            if (shipment.getStatus() != ShipmentStatus.PAYMENT_COMPLETED
                    && shipment.getStatus() != ShipmentStatus.DISPATCHED) {
                throw new ApiException(HttpStatus.BAD_REQUEST,
                        bag.getCode() + " cannot depart until shipment " + shipment.getCode()
                                + " is Payment Completed (current: " + shipment.getStatus().name() + ").");
            }
        }
    }

    @Transactional
    public void markDispatchedForBags(List<Bag> bagsOnManifest, UserAccount actor) {
        Set<Long> seen = bagsOnManifest.stream()
                .map(Bag::getShipment)
                .filter(Objects::nonNull)
                .map(Shipment::getId)
                .collect(Collectors.toSet());
        for (Long shipmentId : seen) {
            Shipment shipment = load(shipmentId);
            if (shipment.getStatus() == ShipmentStatus.PAYMENT_COMPLETED) {
                shipment.setStatus(ShipmentStatus.DISPATCHED);
                shipment.setDispatchedAt(Instant.now());
                journal.audit(null, actor, "KIA", "shipment dispatched " + shipment.getCode(),
                        ShipmentStatus.PAYMENT_COMPLETED.name(), ShipmentStatus.DISPATCHED.name());
            }
        }
    }

    @Transactional
    public void notifyTotalsChanged(Shipment shipment, int previousCount, double previousWeight) {
        if (shipment == null) {
            return;
        }
        if (shipment.getStatus() != ShipmentStatus.SUBMITTED
                && shipment.getStatus() != ShipmentStatus.PAYMENT_COMPLETED) {
            return;
        }
        List<Bag> linked = bags.findByShipmentId(shipment.getId());
        refreshTotals(shipment, linked);
        if (shipment.getBagCount() == previousCount
                && Math.abs(shipment.getTotalWeightKg() - previousWeight) < 0.001) {
            return;
        }
        String payload = "{\"shipmentCode\":\"" + shipment.getCode()
                + "\",\"bagCount\":" + shipment.getBagCount()
                + ",\"totalWeightKg\":" + shipment.getTotalWeightKg()
                + ",\"previousBagCount\":" + previousCount
                + ",\"previousTotalWeightKg\":" + previousWeight + "}";
        notifyFinance("SHIPMENT_TOTALS_CHANGED", shipment, payload);
        notifyKia("SHIPMENT_TOTALS_CHANGED", shipment, payload);
    }

    @Transactional(readOnly = true)
    public PhotoService.StoredFile loadDocument(Long documentId) {
        staff.requireStaff();
        ShipmentDocument doc = documents.findById(documentId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Document was not found."));
        return new PhotoService.StoredFile(objects.get(doc.getFilePath()), doc.getContentType());
    }

    private void refreshTotals(Shipment shipment, List<Bag> linked) {
        shipment.setBagCount(linked.size());
        shipment.setTotalWeightKg(linked.stream().mapToDouble(Bag::getWeightKg).sum());
        if (!linked.isEmpty() && shipment.getBooking() == null) {
            shipment.setBooking(linked.getFirst().getBooking());
        }
    }

    private List<String> missingDocs(Long shipmentId) {
        List<String> missing = new ArrayList<>();
        for (ShipmentDocumentType type : REQUIRED_DOCS) {
            if (!documents.existsByShipmentIdAndDocumentType(shipmentId, type)) {
                missing.add(type.name());
            }
        }
        return missing;
    }

    private void notifyFinance(String template, Shipment shipment, String payload) {
        users.findAll().stream()
                .filter(u -> u.isActive() && (u.getRole() == Role.FINANCE_OFFICER || u.getRole() == Role.ADMIN))
                .map(UserAccount::getEmail)
                .filter(email -> email != null && !email.isBlank())
                .distinct()
                .forEach(email -> notifications.enqueue("EMAIL", email, template, payload));
    }

    private void notifyKia(String template, Shipment shipment, String payload) {
        java.util.LinkedHashSet<String> recipients = new java.util.LinkedHashSet<>();
        users.findAll().stream()
                .filter(u -> u.isActive() && (u.getRole() == Role.KIA_OFFICER || u.getRole() == Role.ADMIN))
                .map(UserAccount::getEmail)
                .filter(email -> email != null && !email.isBlank())
                .forEach(recipients::add);
        if (shipment.getCreatedBy() != null && shipment.getCreatedBy().getEmail() != null) {
            recipients.add(shipment.getCreatedBy().getEmail());
        }
        recipients.forEach(email -> notifications.enqueue("EMAIL", email, template, payload));
    }

    private Shipment load(Long id) {
        return shipments.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Shipment was not found."));
    }

    private ShipmentView toView(Shipment shipment) {
        List<Bag> linked = bags.findByShipmentId(shipment.getId());
        List<ShipmentDocument> docs = documents.findByShipmentIdOrderByUploadedAtAsc(shipment.getId());
        List<String> missing = missingDocs(shipment.getId());
        boolean gateOpen = shipment.getStatus() == ShipmentStatus.PAYMENT_COMPLETED
                || shipment.getStatus() == ShipmentStatus.DISPATCHED;
        return new ShipmentView(
                shipment.getId(),
                shipment.getCode(),
                shipment.getStatus().name(),
                shipment.getBooking() == null ? null : shipment.getBooking().getId(),
                shipment.getBooking() == null ? null : shipment.getBooking().getBookingNumber(),
                shipment.getBagCount(),
                shipment.getTotalWeightKg(),
                shipment.getNotes(),
                shipment.getSupplierAmountMinor(),
                shipment.getSupplierCurrency(),
                shipment.getInvoiceNumber(),
                shipment.getAwbNumber(),
                shipment.getPaymentReference(),
                shipment.getCreatedBy() == null ? null : shipment.getCreatedBy().getFullName(),
                shipment.getSubmittedAt() == null ? null : shipment.getSubmittedAt().toString(),
                shipment.getPaymentCompletedAt() == null ? null : shipment.getPaymentCompletedAt().toString(),
                shipment.getPaymentCompletedBy() == null ? null : shipment.getPaymentCompletedBy().getFullName(),
                shipment.getDispatchedAt() == null ? null : shipment.getDispatchedAt().toString(),
                shipment.getCreatedAt().toString(),
                shipment.getUpdatedAt().toString(),
                linked.stream().map(bag -> new ShipmentBagBrief(
                        bag.getId(),
                        bag.getCode(),
                        bag.getCustomer().getFullName(),
                        bag.getStatus().name(),
                        bag.getWeightKg(),
                        bag.getSealNumber()
                )).toList(),
                docs.stream().map(this::toDocView).toList(),
                missing,
                gateOpen
        );
    }

    private static String normalizeCurrency(String raw) {
        String currency = Texts.optional(raw);
        if (currency == null) {
            return null;
        }
        String normalized = currency.toUpperCase(Locale.ROOT);
        if (normalized.length() != 3 || !normalized.chars().allMatch(Character::isLetter)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Supplier currency must be a 3-letter code.");
        }
        return normalized;
    }

    private ShipmentDocumentView toDocView(ShipmentDocument doc) {
        return new ShipmentDocumentView(
                doc.getId(),
                doc.getDocumentType().name(),
                doc.getOriginalFilename(),
                doc.getContentType(),
                doc.getUploadedBy().getFullName(),
                doc.getUploadedAt().toString()
        );
    }

    private static String extensionFor(String contentType, String filename) {
        if (contentType.contains("pdf")) {
            return "pdf";
        }
        if (contentType.contains("png")) {
            return "png";
        }
        if (contentType.contains("jpeg") || contentType.contains("jpg")) {
            return "jpg";
        }
        if (contentType.contains("webp")) {
            return "webp";
        }
        if (filename != null) {
            int dot = filename.lastIndexOf('.');
            if (dot > 0 && dot < filename.length() - 1) {
                return filename.substring(dot + 1).toLowerCase(Locale.ROOT);
            }
        }
        throw new ApiException(HttpStatus.BAD_REQUEST, "Documents must be PDF, JPEG, PNG, or WebP.");
    }
}
