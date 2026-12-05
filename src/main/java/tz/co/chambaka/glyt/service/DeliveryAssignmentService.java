package tz.co.chambaka.glyt.service;

import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import tz.co.chambaka.glyt.domain.Bag;
import tz.co.chambaka.glyt.domain.DeliveryAssignment;
import tz.co.chambaka.glyt.domain.DeliveryAssignment.Status;
import tz.co.chambaka.glyt.domain.enums.BagStatus;
import tz.co.chambaka.glyt.domain.enums.OpsEnums.*;
import tz.co.chambaka.glyt.domain.enums.Role;
import tz.co.chambaka.glyt.repo.*;
import tz.co.chambaka.glyt.web.ApiException;
import tz.co.chambaka.glyt.web.dto.GlytDtos.*;

@Service
@Transactional
@RequiredArgsConstructor
public class DeliveryAssignmentService {
    public record View(Long id, Long bagId, String bagCode, String hotel, Long driverUserId, Status status,
                       String notes, String failedReason, Instant createdAt, Instant updatedAt) {}
    private static final List<Status> ACTIVE = List.of(Status.ASSIGNED, Status.IN_TRANSIT);
    private final DeliveryAssignmentRepository assignments;
    private final BagRepository bags;
    private final UserAccountRepository users;
    private final StaffContext staff;
    private final BagService custody;
    private final BagQueryService queries;
    private final PhotoService photos;
    private final ExceptionService exceptions;
    private final Journal journal;
    private final GeofenceService geo;

    public record DriverOption(Long id, String fullName) {}

    @Transactional(readOnly = true)
    public List<DriverOption> drivers() {
        staff.require(Role.ZNZ_OFFICER, Role.ADMIN);
        return users.findByRoleAndActiveTrueOrderByFullName(Role.DRIVER).stream()
                .map(u -> new DriverOption(u.getId(), u.getFullName())).toList();
    }

    public View assign(AssignDeliveryRequest request) {
        staff.require(Role.ZNZ_OFFICER, Role.ADMIN);
        if (request.bagId() == null || request.driverUserId() == null) throw bad("Bag and driver are required");
        Bag bag = lock(request.bagId());
        if (!List.of(BagStatus.RECEIVED_ZNZ, BagStatus.STORED, BagStatus.READY).contains(bag.getStatus()))
            throw bad("Only bags received in Zanzibar can be assigned for delivery");
        Texts.required(bag.getBooking().getZanzibarHotel(), "Zanzibar hotel");
        if (active(bag.getId()) != null) throw bad("Bag already has an active assignment");
        var driver = users.findById(request.driverUserId()).filter(u -> u.isActive() && u.getRole() == Role.DRIVER)
                .orElseThrow(() -> bad("Select an active driver"));
        var a = new DeliveryAssignment();
        a.setBag(bag);
        a.setDriver(driver);
        a.setNotes(request.notes());
        journal.audit(bag, staff.account(), "ZNZ", "assigned hotel delivery", null, driver.getFullName());
        return view(assignments.save(a));
    }

    @Transactional(readOnly = true)
    public List<View> mine() {
        staff.require(Role.DRIVER);
        return assignments.findByDriverIdOrderByUpdatedAtDesc(staff.principal().id()).stream().map(this::view).toList();
    }

    public View start(Long id, LocationFix fix) {
        var a = owned(id);
        start(a.getBag().getId(), a, fix);
        return view(a);
    }

    public View complete(Long id, DeliverHotelRequest request) {
        var a = owned(id);
        complete(a.getBag().getId(), a, request);
        return view(a);
    }

    public View fail(Long id, FailDeliveryRequest request) {
        var a = owned(id);
        String reason = Texts.required(request.reason(), "Failure reason");
        var bag = a.getBag();
        var fix = request.fix();
        var location = fix.latitude() == null && fix.longitude() == null && fix.accuracyMeters() == null
                && fix.capturedAt() == null ? null : geo.validateAttempt(fix);
        var actor = staff.account();
        exceptions.open(bag, ExceptionType.FAILED_HOTEL_DELIVERY, Priority.HIGH, reason, actor);
        journal.custody(bag, actor, CustodyEventType.HOTEL_DELIVERY_FAILED, bag.getCurrentLocation(), reason,
                bag.getSealNumber(), bag.getStatus(), bag.getStatus(), location);
        a.setFailedReason(reason);
        change(a, Status.FAILED);
        return view(a);
    }

    // Both API route families share the same ownership checks and atomic state transitions.
    public BagDetail startByBag(Long bagId, LocationFix fix) {
        return start(bagId, forBag(bagId), fix);
    }

    public BagDetail completeByBag(Long bagId, DeliverHotelRequest request) {
        return complete(bagId, forBag(bagId), request);
    }

    public BagDetail driverBag(Long bagId) {
        forBag(bagId);
        return queries.detail(bagId);
    }

    public PhotoView photo(Long id, MultipartFile file) {
        var a = owned(id);
        if (a.getStatus() != Status.IN_TRANSIT) throw bad("Start transit before recording delivery proof");
        return photos.store(a.getBag().getId(), PhotoStage.HOTEL_DELIVERY, file);
    }

    private BagDetail start(Long bagId, DeliveryAssignment a, LocationFix fix) {
        if (a != null && a.getStatus() != Status.ASSIGNED) throw bad("Assignment is not awaiting pickup");
        var result = custody.transitHotel(bagId, fix);
        change(a, Status.IN_TRANSIT);
        return result;
    }

    private BagDetail complete(Long bagId, DeliveryAssignment a, DeliverHotelRequest request) {
        if (a != null && a.getStatus() != Status.IN_TRANSIT) throw bad("Start transit before completing delivery");
        var result = custody.deliverHotel(bagId, request);
        change(a, Status.DELIVERED);
        return result;
    }

    private DeliveryAssignment owned(Long id) {
        staff.require(Role.DRIVER);
        Long bagId = assignments.bagIdFor(id).orElseThrow(this::unavailable);
        var a = forBag(bagId);
        if (!id.equals(a.getId())) throw unavailable();
        return a;
    }

    private DeliveryAssignment forBag(Long id) {
        staff.require(Role.ADMIN, Role.DRIVER);
        lock(id);
        var a = active(id);
        if (staff.principal().role() == Role.DRIVER &&
                (a == null || !a.getDriver().getId().equals(staff.principal().id()))) throw unavailable();
        return a;
    }

    private Bag lock(Long id) {
        return bags.lockForDelivery(id).orElseThrow(this::unavailable);
    }

    private DeliveryAssignment active(Long bagId) {
        return assignments.findByBagIdAndStatusIn(bagId, ACTIVE).orElse(null);
    }

    private void change(DeliveryAssignment a, Status next) {
        if (a != null) {
            a.setStatus(next);
            a.setUpdatedAt(Instant.now());
        }
    }

    private View view(DeliveryAssignment a) {
        var b = a.getBag();
        return new View(a.getId(), b.getId(), b.getCode(), b.getBooking().getZanzibarHotel(), a.getDriver().getId(),
                a.getStatus(), a.getNotes(), a.getFailedReason(), a.getCreatedAt(), a.getUpdatedAt());
    }

    private ApiException bad(String message) { return new ApiException(HttpStatus.BAD_REQUEST, message); }
    private ApiException unavailable() { return new ApiException(HttpStatus.NOT_FOUND, "Active assignment or bag not found"); }
}
