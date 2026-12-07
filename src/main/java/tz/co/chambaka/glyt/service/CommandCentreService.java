package tz.co.chambaka.glyt.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tz.co.chambaka.glyt.domain.Bag;
import tz.co.chambaka.glyt.domain.BaggageException;
import tz.co.chambaka.glyt.domain.Booking;
import tz.co.chambaka.glyt.domain.CustodyEvent;
import tz.co.chambaka.glyt.domain.Partner;
import tz.co.chambaka.glyt.domain.PaymentTransaction;
import tz.co.chambaka.glyt.domain.Shipment;
import tz.co.chambaka.glyt.domain.SupportCase;
import tz.co.chambaka.glyt.domain.enums.BagStatus;
import tz.co.chambaka.glyt.domain.enums.OpsEnums.CaseStatus;
import tz.co.chambaka.glyt.domain.enums.OpsEnums.CustodyEventType;
import tz.co.chambaka.glyt.domain.enums.OpsEnums.ExceptionStatus;
import tz.co.chambaka.glyt.domain.enums.OpsEnums.Priority;
import tz.co.chambaka.glyt.repo.BagRepository;
import tz.co.chambaka.glyt.repo.BaggageExceptionRepository;
import tz.co.chambaka.glyt.repo.BookingRepository;
import tz.co.chambaka.glyt.repo.CustodyEventRepository;
import tz.co.chambaka.glyt.repo.PartnerRepository;
import tz.co.chambaka.glyt.repo.PaymentTransactionRepository;
import tz.co.chambaka.glyt.repo.ShipmentRepository;
import tz.co.chambaka.glyt.repo.SupportCaseRepository;
import tz.co.chambaka.glyt.web.dto.GlytDtos.ActionItem;
import tz.co.chambaka.glyt.web.dto.GlytDtos.ChannelSplit;
import tz.co.chambaka.glyt.web.dto.GlytDtos.CommandCentreView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.CommercialKpis;
import tz.co.chambaka.glyt.web.dto.GlytDtos.DepartmentCard;
import tz.co.chambaka.glyt.web.dto.GlytDtos.FinanceCashKpis;
import tz.co.chambaka.glyt.web.dto.GlytDtos.IntegrityKpis;
import tz.co.chambaka.glyt.web.dto.GlytDtos.OpsKpis;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PartnerPeriodRow;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PipelineStage;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class CommandCentreService {

    private static final ZoneId DAR = ZoneId.of("Africa/Dar_es_Salaam");
    private static final DateTimeFormatter ISO_DATE = DateTimeFormatter.ISO_LOCAL_DATE;
    private static final Set<CaseStatus> CLOSED_CASES = EnumSet.of(CaseStatus.RESOLVED, CaseStatus.CLOSED);
    private final StaffContext staff;
    private final BagRepository bags;
    private final BookingRepository bookings;
    private final PaymentTransactionRepository payments;
    private final ShipmentRepository shipments;
    private final BaggageExceptionRepository exceptions;
    private final SupportCaseRepository cases;
    private final CustodyEventRepository custody;
    private final PartnerRepository partners;
    private final ExceptionService exceptionService;

    public CommandCentreService(
            StaffContext staff,
            BagRepository bags,
            BookingRepository bookings,
            PaymentTransactionRepository payments,
            ShipmentRepository shipments,
            BaggageExceptionRepository exceptions,
            SupportCaseRepository cases,
            CustodyEventRepository custody,
            PartnerRepository partners,
            ExceptionService exceptionService
    ) {
        this.staff = staff;
        this.bags = bags;
        this.bookings = bookings;
        this.payments = payments;
        this.shipments = shipments;
        this.exceptions = exceptions;
        this.cases = cases;
        this.custody = custody;
        this.partners = partners;
        this.exceptionService = exceptionService;
    }

    @Transactional(readOnly = true)
    public CommandCentreView load(String period, String from, String to, String route, Long partnerId) {
        staff.requireStaff();
        Instant asOf = Instant.now();
        PeriodWindow window = resolvePeriod(period, from, to);
        PeriodWindow prior = priorEquivalent(window);

        List<Booking> allBookings = bookings.findAll();
        List<PaymentTransaction> allPayments = payments.findAll();
        List<Shipment> allShipments = shipments.findAll();
        List<Bag> allBags = bags.findAll();
        List<BaggageException> openExceptions = exceptions.findByStatusOrderByCreatedAtDesc(ExceptionStatus.OPEN);
        List<SupportCase> overdueCases = cases.findOverdue(asOf, CLOSED_CASES);
        List<CustodyEvent> recentCustody = custody.findAll().stream()
                .filter(e -> !e.getCreatedAt().isBefore(window.start()))
                .filter(e -> e.getCreatedAt().isBefore(window.end()))
                .toList();

        CommercialKpis commercial = commercial(allBookings, allPayments, window, prior, partnerId);
        FinanceCashKpis finance = finance(allPayments, allShipments, window, partnerId);
        List<PipelineStage> pipeline = pipeline(allBags);
        long activeCustody = pipeline.stream().mapToLong(PipelineStage::count).sum();
        long deliveredExcluded = bags.countByStatus(BagStatus.DELIVERED_HOTEL)
                + bags.countByStatus(BagStatus.COLLECTED);

        OpsKpis operations = operations(allBags, openExceptions, recentCustody, window);
        List<DepartmentCard> departments = departments(allBags, openExceptions, overdueCases, allPayments);
        List<ActionItem> actionCentre = actionCentre(openExceptions, overdueCases, allPayments, asOf);
        IntegrityKpis integrity = integrity(recentCustody, custody.findAll());
        List<PartnerPeriodRow> partnerRows = partnerRows(allBookings, allPayments, overdueCases, window);

        return new CommandCentreView(
                window.periodLabel(),
                window.fromDate().format(ISO_DATE),
                window.toDateInclusive().format(ISO_DATE),
                asOf.toString(),
                asOf.toString(),
                route == null || route.isBlank() ? "KIA-ZNZ" : route.trim().toUpperCase(Locale.ROOT),
                partnerId,
                commercial,
                finance,
                pipeline,
                activeCustody,
                deliveredExcluded,
                operations,
                departments,
                actionCentre,
                integrity,
                partnerRows
        );
    }

    private CommercialKpis commercial(
            List<Booking> allBookings,
            List<PaymentTransaction> allPayments,
            PeriodWindow window,
            PeriodWindow prior,
            Long partnerId
    ) {
        List<Booking> periodBookings = allBookings.stream()
                .filter(b -> inWindow(b.getCreatedAt(), window))
                .filter(b -> partnerMatches(b, partnerId))
                .toList();
        List<Booking> priorBookings = allBookings.stream()
                .filter(b -> inWindow(b.getCreatedAt(), prior))
                .filter(b -> partnerMatches(b, partnerId))
                .toList();

        long salesVolume = periodBookings.stream()
                .mapToLong(b -> b.getEstimatedBagCount() == null ? 1L : Math.max(1, b.getEstimatedBagCount()))
                .sum();
        long priorVolume = priorBookings.stream()
                .mapToLong(b -> b.getEstimatedBagCount() == null ? 1L : Math.max(1, b.getEstimatedBagCount()))
                .sum();

        long salesValue = periodBookings.stream()
                .mapToLong(b -> b.getGuestFacingAmountMinor() == null ? 0L : b.getGuestFacingAmountMinor())
                .sum();

        List<PaymentTransaction> succeeded = succeededInWindow(allPayments, window, partnerId);
        List<PaymentTransaction> priorSucceeded = succeededInWindow(allPayments, prior, partnerId);
        long revenue = netCollections(succeeded);
        long priorRevenue = netCollections(priorSucceeded);

        Set<Long> customerIds = periodBookings.stream()
                .map(b -> b.getCustomer() == null ? null : b.getCustomer().getId())
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        long cancelled = periodBookings.stream()
                .filter(b -> "CANCELLED".equalsIgnoreCase(b.getStatus()))
                .count();

        Map<String, long[]> channels = new HashMap<>();
        for (Booking booking : periodBookings) {
            String channel = booking.getChannel() == null ? "UNKNOWN" : booking.getChannel();
            long[] row = channels.computeIfAbsent(channel, k -> new long[2]);
            row[0] += 1;
            row[1] += booking.getGuestFacingAmountMinor() == null ? 0L : booking.getGuestFacingAmountMinor();
        }
        List<ChannelSplit> split = channels.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(e -> new ChannelSplit(e.getKey(), e.getValue()[0], e.getValue()[1]))
                .toList();

        String currency = succeeded.stream()
                .map(PaymentTransaction::getCurrency)
                .filter(Objects::nonNull)
                .findFirst()
                .orElse("USD");

        return new CommercialKpis(
                salesVolume,
                salesValue,
                revenue,
                customerIds.size(),
                cancelled,
                currency,
                split,
                growth(salesVolume, priorVolume),
                growth(revenue, priorRevenue)
        );
    }

    private FinanceCashKpis finance(
            List<PaymentTransaction> allPayments,
            List<Shipment> allShipments,
            PeriodWindow window,
            Long partnerId
    ) {
        List<PaymentTransaction> succeeded = succeededInWindow(allPayments, window, partnerId);
        long collections = succeeded.stream().mapToLong(PaymentTransaction::getAmountMinor).sum();
        long refunds = succeeded.stream()
                .mapToLong(p -> p.getRefundAmountMinor() == null ? 0L : p.getRefundAmountMinor())
                .sum();
        long supplier = allShipments.stream()
                .filter(s -> s.getPaymentCompletedAt() != null && inWindow(s.getPaymentCompletedAt(), window))
                .mapToLong(s -> s.getSupplierAmountMinor() == null ? 0L : s.getSupplierAmountMinor())
                .sum();
        String currency = succeeded.stream()
                .map(PaymentTransaction::getCurrency)
                .filter(Objects::nonNull)
                .findFirst()
                .orElse("USD");
        return new FinanceCashKpis(
                collections,
                refunds,
                supplier,
                collections - refunds - supplier,
                currency,
                "CASH_PROVISIONAL"
        );
    }

    private List<PipelineStage> pipeline(List<Bag> allBags) {
        return List.of(
                stage("RECEIVED_KIA", "Received at KIA", BagStatus.RECEIVED_KIA, allBags),
                stage("SEALED", "Sealed / ready for airline", BagStatus.SEALED, allBags),
                stage("HANDED_AIRLINE", "With airline", BagStatus.HANDED_AIRLINE, allBags),
                stage("RECEIVED_ZNZ", "Received in Zanzibar", BagStatus.RECEIVED_ZNZ, allBags),
                stage("STORED", "Zanzibar storage", BagStatus.STORED, allBags),
                stage("READY", "Hotel delivery / handover", BagStatus.READY, allBags),
                stage("IN_TRANSIT_HOTEL", "En route to hotel", BagStatus.IN_TRANSIT_HOTEL, allBags)
        );
    }

    private PipelineStage stage(String key, String label, BagStatus status, List<Bag> allBags) {
        long count = allBags.stream().filter(b -> b.getStatus() == status).count();
        return new PipelineStage(key, label, count);
    }

    private OpsKpis operations(
            List<Bag> allBags,
            List<BaggageException> openExceptions,
            List<CustodyEvent> recentCustody,
            PeriodWindow window
    ) {
        long deliveriesCompleted = recentCustody.stream()
                .filter(e -> e.getEventType() == CustodyEventType.HOTEL_DELIVERY
                        || e.getEventType() == CustodyEventType.CUSTOMER_RELEASE)
                .count();
        long deliveriesFailed = recentCustody.stream()
                .filter(e -> e.getEventType() == CustodyEventType.HOTEL_DELIVERY_FAILED)
                .count();
        var views = openExceptions.stream().map(exceptionService::toView).toList();
        long overdue = views.stream().filter(v -> Boolean.TRUE.equals(v.overdue())).count();
        long open = openExceptions.size();
        long resolvedInPeriod = exceptions.findAll().stream()
                .filter(e -> e.getStatus() == ExceptionStatus.RESOLVED)
                .filter(e -> e.getResolvedAt() != null && inWindow(e.getResolvedAt(), window))
                .count();
        long totalTouched = open + resolvedInPeriod;
        Double sla = totalTouched == 0 ? 100.0 : round1(100.0 * (totalTouched - overdue) / (double) totalTouched);
        return new OpsKpis(deliveriesCompleted, deliveriesFailed, open, overdue, sla);
    }

    private List<DepartmentCard> departments(
            List<Bag> allBags,
            List<BaggageException> openExceptions,
            List<SupportCase> overdueCases,
            List<PaymentTransaction> allPayments
    ) {
        long kia = allBags.stream()
                .filter(b -> b.getStatus() == BagStatus.RECEIVED_KIA
                        || b.getStatus() == BagStatus.SEALED
                        || b.getStatus() == BagStatus.BOOKED)
                .count();
        long airline = allBags.stream().filter(b -> b.getStatus() == BagStatus.HANDED_AIRLINE).count();
        long znz = allBags.stream()
                .filter(b -> b.getStatus() == BagStatus.RECEIVED_ZNZ
                        || b.getStatus() == BagStatus.STORED
                        || b.getStatus() == BagStatus.READY)
                .count();
        long logistics = allBags.stream()
                .filter(b -> b.getStatus() == BagStatus.IN_TRANSIT_HOTEL || b.getStatus() == BagStatus.READY)
                .count();
        long pendingPayments = allPayments.stream()
                .filter(p -> "PENDING".equalsIgnoreCase(p.getStatus()))
                .count();
        long openCx = cases.findAll().stream()
                .filter(c -> !CLOSED_CASES.contains(c.getStatus()))
                .count();

        return List.of(
                new DepartmentCard("kia", "KIA Operations", kia, "Bags at KIA", airline, "Airline handovers", "workload"),
                new DepartmentCard("znz", "Zanzibar Operations", znz, "Bags in Zanzibar", openExceptions.size(), "Open exceptions", "workload"),
                new DepartmentCard("logistics", "Logistics", logistics, "Deliveries in play",
                        allBags.stream().filter(b -> b.getStatus() == BagStatus.DELIVERED_HOTEL).count(),
                        "Hotel deliveries done", "bags"),
                new DepartmentCard("finance", "Finance", pendingPayments, "Pending payments",
                        shipments.findAll().stream().filter(s -> s.getPaymentCompletedAt() == null && s.getSupplierAmountMinor() != null).count(),
                        "Awaiting supplier payment", "payments"),
                new DepartmentCard("cx", "Customer Experience", openCx, "Open cases", overdueCases.size(), "Overdue", "cx"),
                new DepartmentCard("partners", "Business Partners", partners.count(), "Partners",
                        openExceptions.size(), "Open issues", "partners")
        );
    }

    private List<ActionItem> actionCentre(
            List<BaggageException> openExceptions,
            List<SupportCase> overdueCases,
            List<PaymentTransaction> allPayments,
            Instant asOf
    ) {
        List<ActionItem> items = new ArrayList<>();
        for (var view : openExceptions.stream().map(exceptionService::toView).toList()) {
            items.add(new ActionItem(
                    "exc-" + view.id(),
                    categoryForException(view.type()),
                    view.typeLabel() + " · " + view.bagCode(),
                    view.priority(),
                    view.assignedTo() == null || view.assignedTo().isBlank() ? "Unassigned" : view.assignedTo(),
                    view.createdAt(),
                    view.dueAt(),
                    Boolean.TRUE.equals(view.overdue()),
                    view.ageHours(),
                    "exceptions:" + view.id()
            ));
        }
        for (SupportCase row : overdueCases) {
            long age = row.getCreatedAt() == null ? 0L : Duration.between(row.getCreatedAt(), asOf).toHours();
            items.add(new ActionItem(
                    "cx-" + row.getId(),
                    "CX_EXCEPTION",
                    row.getCaseNumber() + " · " + (row.getCategory() == null ? "Case" : row.getCategory()),
                    row.getPriority() == null ? Priority.NORMAL.name() : row.getPriority().name(),
                    row.getOwner() == null ? "Unassigned" : row.getOwner().getFullName(),
                    row.getCreatedAt() == null ? null : row.getCreatedAt().toString(),
                    row.getDueAt() == null ? null : row.getDueAt().toString(),
                    true,
                    age,
                    "cx:" + row.getId()
            ));
        }
        allPayments.stream()
                .filter(p -> "PENDING".equalsIgnoreCase(p.getStatus()))
                .limit(20)
                .forEach(p -> items.add(new ActionItem(
                        "pay-" + p.getId(),
                        "PAYMENT_EXCEPTION",
                        "Pending payment #" + p.getId(),
                        Priority.HIGH.name(),
                        "Finance",
                        p.getCreatedAt() == null ? null : p.getCreatedAt().toString(),
                        null,
                        Duration.between(p.getCreatedAt(), asOf).toHours() > 24,
                        Duration.between(p.getCreatedAt(), asOf).toHours(),
                        "payments:" + p.getId()
                )));
        items.sort(Comparator
                .comparing(ActionItem::overdue).reversed()
                .thenComparing(ActionItem::priority, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(ActionItem::ageHours, Comparator.reverseOrder()));
        return items.stream().limit(40).toList();
    }

    private IntegrityKpis integrity(List<CustodyEvent> periodEvents, List<CustodyEvent> allEvents) {
        long failures = periodEvents.stream()
                .filter(e -> e.getLatitude() != null || e.getLongitude() != null)
                .filter(e -> !e.isLocationValid())
                .count();
        long overrides = periodEvents.stream()
                .filter(e -> e.getValidationNote() != null && !e.getValidationNote().isBlank())
                .filter(e -> !e.isLocationValid())
                .count();
        long recentInvalid = allEvents.stream()
                .filter(e -> !e.isLocationValid())
                .filter(e -> e.getCreatedAt().isAfter(Instant.now().minus(Duration.ofDays(7))))
                .count();
        return new IntegrityKpis(failures, overrides, recentInvalid);
    }

    private List<PartnerPeriodRow> partnerRows(
            List<Booking> allBookings,
            List<PaymentTransaction> allPayments,
            List<SupportCase> overdueCases,
            PeriodWindow window
    ) {
        Map<Long, PartnerPeriodRow> rows = new HashMap<>();
        for (Booking booking : allBookings) {
            if (booking.getPartner() == null || !inWindow(booking.getCreatedAt(), window)) {
                continue;
            }
            Partner partner = booking.getPartner();
            PartnerPeriodRow current = rows.getOrDefault(
                    partner.getId(),
                    new PartnerPeriodRow(partner.getId(), displayName(partner), 0, 0, 0, 0)
            );
            rows.put(partner.getId(), new PartnerPeriodRow(
                    current.partnerId(),
                    current.partnerName(),
                    current.bookings() + 1,
                    current.paidBookings(),
                    current.revenueMinor(),
                    current.openIssues()
            ));
        }
        for (PaymentTransaction payment : succeededInWindow(allPayments, window, null)) {
            if (payment.getBooking() == null || payment.getBooking().getPartner() == null) {
                continue;
            }
            Partner partner = payment.getBooking().getPartner();
            PartnerPeriodRow current = rows.getOrDefault(
                    partner.getId(),
                    new PartnerPeriodRow(partner.getId(), displayName(partner), 0, 0, 0, 0)
            );
            long net = payment.getAmountMinor() - (payment.getRefundAmountMinor() == null ? 0L : payment.getRefundAmountMinor());
            rows.put(partner.getId(), new PartnerPeriodRow(
                    current.partnerId(),
                    current.partnerName(),
                    current.bookings(),
                    current.paidBookings() + 1,
                    current.revenueMinor() + net,
                    current.openIssues()
            ));
        }
        long openIssues = overdueCases.size();
        return rows.values().stream()
                .map(r -> new PartnerPeriodRow(
                        r.partnerId(),
                        r.partnerName(),
                        r.bookings(),
                        r.paidBookings(),
                        r.revenueMinor(),
                        openIssues
                ))
                .sorted(Comparator.comparing(PartnerPeriodRow::revenueMinor).reversed())
                .limit(20)
                .toList();
    }

    private static String displayName(Partner partner) {
        if (partner.getDisplayName() != null && !partner.getDisplayName().isBlank()) {
            return partner.getDisplayName();
        }
        return partner.getLegalName();
    }

    private static String categoryForException(String type) {
        if (type == null) return "STAFF_EXCEPTION";
        return switch (type) {
            case "SEAL_MISMATCH", "SEAL_DAMAGED" -> "SECURITY_EXCEPTION";
            case "MANIFEST_DISCREPANCY", "NOT_RECEIVED", "WRONG_BAG" -> "MISSING_BAGGAGE";
            case "FAILED_HOTEL_DELIVERY" -> "DELIVERY_EXCEPTION";
            case "AIRLINE_HANDOVER", "DELAYED" -> "SHIPMENT_DELAY";
            case "COLLECTION_DELAYED" -> "SLA_BREACHED";
            default -> "STAFF_EXCEPTION";
        };
    }

    private List<PaymentTransaction> succeededInWindow(
            List<PaymentTransaction> allPayments,
            PeriodWindow window,
            Long partnerId
    ) {
        return allPayments.stream()
                .filter(p -> isSucceededFamily(p.getStatus()))
                .filter(p -> {
                    Instant when = p.getPaidAt() != null ? p.getPaidAt() : p.getCreatedAt();
                    return inWindow(when, window);
                })
                .filter(p -> partnerId == null
                        || (p.getBooking() != null
                        && p.getBooking().getPartner() != null
                        && partnerId.equals(p.getBooking().getPartner().getId())))
                .toList();
    }

    private static boolean isSucceededFamily(String status) {
        if (status == null) return false;
        String s = status.toUpperCase(Locale.ROOT);
        return "SUCCEEDED".equals(s) || "PARTIALLY_REFUNDED".equals(s) || "REFUNDED".equals(s);
    }

    private static long netCollections(List<PaymentTransaction> rows) {
        return rows.stream()
                .mapToLong(p -> p.getAmountMinor() - (p.getRefundAmountMinor() == null ? 0L : p.getRefundAmountMinor()))
                .sum();
    }

    private static boolean partnerMatches(Booking booking, Long partnerId) {
        if (partnerId == null) return true;
        return booking.getPartner() != null && partnerId.equals(booking.getPartner().getId());
    }

    private static boolean inWindow(Instant instant, PeriodWindow window) {
        return instant != null && !instant.isBefore(window.start()) && instant.isBefore(window.end());
    }

    private static Double growth(long current, long prior) {
        if (prior == 0) {
            return current == 0 ? 0.0 : 100.0;
        }
        return round1(((current - prior) * 100.0) / prior);
    }

    private static double round1(double value) {
        return Math.round(value * 10.0) / 10.0;
    }

    static PeriodWindow resolvePeriod(String period, String from, String to) {
        String label = period == null || period.isBlank() ? "TODAY" : period.trim().toUpperCase(Locale.ROOT);
        LocalDate today = LocalDate.now(DAR);
        return switch (label) {
            case "YESTERDAY" -> window("YESTERDAY", today.minusDays(1), today.minusDays(1));
            case "WEEK" -> window("WEEK", today.minusDays(6), today);
            case "MTD" -> window("MTD", today.withDayOfMonth(1), today);
            case "YTD" -> window("YTD", today.withDayOfYear(1), today);
            case "CUSTOM" -> {
                LocalDate start = from == null || from.isBlank() ? today : LocalDate.parse(from);
                LocalDate end = to == null || to.isBlank() ? today : LocalDate.parse(to);
                if (end.isBefore(start)) {
                    LocalDate tmp = start;
                    start = end;
                    end = tmp;
                }
                yield window("CUSTOM", start, end);
            }
            default -> window("TODAY", today, today);
        };
    }

    private static PeriodWindow priorEquivalent(PeriodWindow window) {
        long days = Duration.between(window.start(), window.end()).toDays();
        if (days <= 0) days = 1;
        Instant start = window.start().minus(Duration.ofDays(days));
        Instant end = window.start();
        LocalDate from = LocalDateTime.ofInstant(start, DAR).toLocalDate();
        LocalDate to = LocalDateTime.ofInstant(end.minusSeconds(1), DAR).toLocalDate();
        return new PeriodWindow(window.periodLabel() + "_PRIOR", from, to, start, end);
    }

    private static PeriodWindow window(String label, LocalDate from, LocalDate toInclusive) {
        Instant start = from.atStartOfDay(DAR).toInstant();
        Instant end = toInclusive.plusDays(1).atStartOfDay(DAR).toInstant();
        return new PeriodWindow(label, from, toInclusive, start, end);
    }

    record PeriodWindow(String periodLabel, LocalDate fromDate, LocalDate toDateInclusive, Instant start, Instant end) {}
}
