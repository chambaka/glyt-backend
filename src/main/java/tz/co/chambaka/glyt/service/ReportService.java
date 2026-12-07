package tz.co.chambaka.glyt.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tz.co.chambaka.glyt.domain.Bag;
import tz.co.chambaka.glyt.domain.BaggageException;
import tz.co.chambaka.glyt.domain.Booking;
import tz.co.chambaka.glyt.domain.Manifest;
import tz.co.chambaka.glyt.domain.Partner;
import tz.co.chambaka.glyt.domain.PaymentTransaction;
import tz.co.chambaka.glyt.domain.enums.BagStatus;
import tz.co.chambaka.glyt.repo.BagRepository;
import tz.co.chambaka.glyt.repo.BaggageExceptionRepository;
import tz.co.chambaka.glyt.repo.BookingRepository;
import tz.co.chambaka.glyt.repo.ManifestBagRepository;
import tz.co.chambaka.glyt.repo.ManifestRepository;
import tz.co.chambaka.glyt.repo.PaymentTransactionRepository;
import tz.co.chambaka.glyt.repo.StorageLocationRepository;
import tz.co.chambaka.glyt.web.ApiException;
import tz.co.chambaka.glyt.web.dto.GlytDtos.DayPoint;
import tz.co.chambaka.glyt.web.dto.GlytDtos.NamedAmount;
import tz.co.chambaka.glyt.web.dto.GlytDtos.NamedCount;
import tz.co.chambaka.glyt.web.dto.GlytDtos.ReportsAnalyticsView;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class ReportService {

    private static final ZoneId DAR = ZoneId.of("Africa/Dar_es_Salaam");
    private static final DateTimeFormatter ISO_DATE = DateTimeFormatter.ISO_LOCAL_DATE;
    private static final Set<BagStatus> DELIVERED = EnumSet.of(
            BagStatus.DELIVERED_HOTEL,
            BagStatus.COLLECTED,
            BagStatus.CANCELLED
    );

    private final BagRepository bags;
    private final ManifestRepository manifests;
    private final BaggageExceptionRepository exceptions;
    private final StorageLocationRepository storage;
    private final ManifestBagRepository links;
    private final BookingRepository bookings;
    private final PaymentTransactionRepository payments;
    private final PortalDepthService portal;

    public ReportService(
            BagRepository bags,
            ManifestRepository manifests,
            BaggageExceptionRepository exceptions,
            StorageLocationRepository storage,
            ManifestBagRepository links,
            BookingRepository bookings,
            PaymentTransactionRepository payments,
            PortalDepthService portal
    ) {
        this.bags = bags;
        this.manifests = manifests;
        this.exceptions = exceptions;
        this.storage = storage;
        this.links = links;
        this.bookings = bookings;
        this.payments = payments;
        this.portal = portal;
    }

    @Transactional(readOnly = true)
    public String csv(String type, String from, String to, String status, String airline) {
        LocalDate start = from == null || from.isBlank() ? null : LocalDate.parse(from);
        LocalDate end = to == null || to.isBlank() ? null : LocalDate.parse(to);
        return switch (type) {
            case "movement", "movements" -> movement(start, end, status);
            case "manifests" -> manifestReport(start, end, airline);
            case "storage" -> storageReport();
            case "exceptions" -> exceptionReport();
            case "daily" -> movement(LocalDate.now(DAR), LocalDate.now(DAR), status);
            case "collections" -> collections(start, end);
            case "sales", "channel-conversion" -> salesReport(start, end);
            case "payments" -> paymentsReport(start, end);
            case "partners" -> partnersReport(start, end);
            case "custody" -> custodyReport();
            case "audits" -> portal.auditsCsv();
            default -> throw new ApiException(HttpStatus.BAD_REQUEST, "Report type is not recognised.");
        };
    }

    @Transactional(readOnly = true)
    public ReportsAnalyticsView analytics(String from, String to) {
        LocalDate end = to == null || to.isBlank() ? LocalDate.now(DAR) : LocalDate.parse(to);
        LocalDate start = from == null || from.isBlank() ? end.minusDays(13) : LocalDate.parse(from);
        if (start.isAfter(end)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "From date must be on or before to date.");
        }

        List<Booking> bookingsInRange = bookings.findAll().stream()
                .filter(b -> inRange(b.getCreatedAt().atZone(DAR).toLocalDate(), start, end))
                .toList();
        List<PaymentTransaction> paymentsInRange = payments.findAllByOrderByCreatedAtDesc().stream()
                .filter(tx -> inRange(tx.getCreatedAt().atZone(DAR).toLocalDate(), start, end))
                .toList();
        List<Bag> allBags = bags.findAll();
        List<BaggageException> allExceptions = exceptions.findAllByOrderByCreatedAtDesc();

        Map<LocalDate, long[]> trend = new LinkedHashMap<>();
        for (LocalDate day = start; !day.isAfter(end); day = day.plusDays(1)) {
            trend.put(day, new long[]{0L, 0L});
        }
        Map<Long, Long> paidByBooking = paymentsInRange.stream()
                .filter(this::isPaid)
                .filter(tx -> tx.getBooking() != null)
                .collect(Collectors.toMap(
                        tx -> tx.getBooking().getId(),
                        PaymentTransaction::getAmountMinor,
                        Long::sum,
                        LinkedHashMap::new
                ));

        for (Booking booking : bookingsInRange) {
            LocalDate day = booking.getCreatedAt().atZone(DAR).toLocalDate();
            long[] point = trend.get(day);
            if (point != null) {
                point[0]++;
                point[1] += paidByBooking.getOrDefault(booking.getId(), 0L);
            }
        }

        Map<String, long[]> channel = new LinkedHashMap<>();
        Map<String, long[]> partners = new LinkedHashMap<>();
        for (Booking booking : bookingsInRange) {
            String channelKey = blankTo(booking.getChannel(), "UNKNOWN");
            long[] ch = channel.computeIfAbsent(channelKey, k -> new long[]{0L, 0L});
            ch[0]++;
            long paid = paidByBooking.getOrDefault(booking.getId(), 0L);
            ch[1] += paid;
            if (booking.getPartner() != null) {
                Partner partner = booking.getPartner();
                String name = blankTo(partner.getDisplayName(), blankTo(partner.getLegalName(), "Partner " + partner.getId()));
                long[] pr = partners.computeIfAbsent(name, k -> new long[]{0L, 0L});
                pr[0]++;
                pr[1] += paid;
            }
        }

        Map<String, Long> bagStatus = allBags.stream()
                .collect(Collectors.groupingBy(b -> b.getStatus().staffLabel(), LinkedHashMap::new, Collectors.counting()));
        Map<String, Long> exceptionTypes = allExceptions.stream()
                .collect(Collectors.groupingBy(e -> e.getType().label(), LinkedHashMap::new, Collectors.counting()));
        Map<String, Long> paymentStatus = paymentsInRange.stream()
                .collect(Collectors.groupingBy(tx -> blankTo(tx.getStatus(), "UNKNOWN"), LinkedHashMap::new, Collectors.counting()));

        long paidRevenue = paymentsInRange.stream().filter(this::isPaid).mapToLong(PaymentTransaction::getAmountMinor).sum();
        long openExceptions = allExceptions.stream()
                .filter(e -> e.getStatus() != null && "OPEN".equalsIgnoreCase(e.getStatus().name()))
                .count();
        long inCustody = allBags.stream().filter(b -> !DELIVERED.contains(b.getStatus())).count();
        String currency = paymentsInRange.stream()
                .map(PaymentTransaction::getCurrency)
                .filter(Objects::nonNull)
                .findFirst()
                .orElse("USD");

        List<DayPoint> bookingsTrend = trend.entrySet().stream()
                .map(e -> new DayPoint(e.getKey().format(ISO_DATE), e.getValue()[0], e.getValue()[1]))
                .toList();
        List<NamedCount> channelBookings = channel.entrySet().stream()
                .sorted(Comparator.comparingLong((Map.Entry<String, long[]> e) -> e.getValue()[0]).reversed())
                .map(e -> new NamedCount(e.getKey(), e.getValue()[0]))
                .toList();
        List<NamedAmount> channelRevenue = channel.entrySet().stream()
                .sorted(Comparator.comparingLong((Map.Entry<String, long[]> e) -> e.getValue()[1]).reversed())
                .map(e -> new NamedAmount(e.getKey(), e.getValue()[1]))
                .toList();
        List<NamedCount> bagStatusSeries = bagStatus.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .map(e -> new NamedCount(e.getKey(), e.getValue()))
                .toList();
        List<NamedCount> exceptionSeries = exceptionTypes.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .map(e -> new NamedCount(e.getKey(), e.getValue()))
                .limit(8)
                .toList();
        List<NamedCount> paymentSeries = paymentStatus.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                .map(e -> new NamedCount(e.getKey(), e.getValue()))
                .toList();
        List<NamedAmount> partnerRevenue = partners.entrySet().stream()
                .sorted(Comparator.comparingLong((Map.Entry<String, long[]> e) -> e.getValue()[1]).reversed())
                .map(e -> new NamedAmount(e.getKey(), e.getValue()[1]))
                .limit(8)
                .toList();

        return new ReportsAnalyticsView(
                start.format(ISO_DATE),
                end.format(ISO_DATE),
                currency,
                bookingsInRange.size(),
                paidRevenue,
                openExceptions,
                inCustody,
                bookingsTrend,
                channelBookings,
                channelRevenue,
                bagStatusSeries,
                exceptionSeries,
                paymentSeries,
                partnerRevenue
        );
    }

    private String movement(LocalDate start, LocalDate end, String status) {
        StringBuilder csv = new StringBuilder("bag_id,customer,status,location,weight_kg,seal,manifest,storage,updated\n");
        for (Bag bag : bags.findAll()) {
            if (!inRange(bag.getUpdatedAt().atZone(DAR).toLocalDate(), start, end)) {
                continue;
            }
            if (status != null && !status.isBlank() && !bag.getStatus().name().equalsIgnoreCase(status)) {
                continue;
            }
            csv.append(row(List.of(
                    bag.getCode(),
                    bag.getCustomer().getFullName(),
                    bag.getStatus().staffLabel(),
                    bag.getCurrentLocation(),
                    String.valueOf(bag.getWeightKg()),
                    bag.getSealNumber(),
                    bag.getManifest() == null ? "" : bag.getManifest().getNumber(),
                    bag.getStorageLocation() == null ? "" : bag.getStorageLocation().getCode(),
                    bag.getUpdatedAt().toString()
            )));
        }
        return csv.toString();
    }

    private String manifestReport(LocalDate start, LocalDate end, String airline) {
        StringBuilder csv = new StringBuilder("manifest,date,airline,flight,route,status,bags,weight_kg,prepared_by\n");
        for (Manifest manifest : manifests.findAllByOrderByCreatedAtDesc()) {
            if (!inRange(LocalDate.parse(manifest.getManifestDate()), start, end)) {
                continue;
            }
            if (airline != null && !airline.isBlank() && !manifest.getAirline().toLowerCase().contains(airline.toLowerCase())) {
                continue;
            }
            List<Bag> included = links.findByManifestId(manifest.getId()).stream().map(tz.co.chambaka.glyt.domain.ManifestBag::getBag).toList();
            csv.append(row(List.of(
                    manifest.getNumber(),
                    manifest.getManifestDate(),
                    manifest.getAirline(),
                    manifest.getFlightNumber(),
                    manifest.getRoute(),
                    manifest.getStatus().name(),
                    String.valueOf(included.size()),
                    String.valueOf(included.stream().mapToDouble(Bag::getWeightKg).sum()),
                    manifest.getPreparedBy().getFullName()
            )));
        }
        return csv.toString();
    }

    private String storageReport() {
        StringBuilder csv = new StringBuilder("position,status,bag_id,customer,expected_collection\n");
        for (var location : storage.findAllByOrderByCodeAsc()) {
            Bag bag = bags.findByStorageLocationId(location.getId()).orElse(null);
            csv.append(row(List.of(
                    location.getCode(),
                    bag == null ? "Available" : "Occupied",
                    bag == null ? "" : bag.getCode(),
                    bag == null ? "" : bag.getCustomer().getFullName(),
                    bag == null ? "" : bag.getBooking().getZanzibarTravelDate()
            )));
        }
        return csv.toString();
    }

    private String exceptionReport() {
        StringBuilder csv = new StringBuilder("id,bag_id,type,priority,status,location,raised_at,description\n");
        for (BaggageException row : exceptions.findAllByOrderByCreatedAtDesc()) {
            csv.append(row(List.of(
                    String.valueOf(row.getId()),
                    row.getBag().getCode(),
                    row.getType().label(),
                    row.getPriority().name(),
                    row.getStatus().name(),
                    row.getLocation(),
                    row.getCreatedAt().toString(),
                    row.getDescription()
            )));
        }
        return csv.toString();
    }

    private String collections(LocalDate start, LocalDate end) {
        StringBuilder csv = new StringBuilder("bag_id,customer,collected_at,storage_freed\n");
        for (Bag bag : bags.findByStatus(BagStatus.COLLECTED)) {
            if (!inRange(bag.getUpdatedAt().atZone(DAR).toLocalDate(), start, end)) {
                continue;
            }
            csv.append(row(List.of(bag.getCode(), bag.getCustomer().getFullName(), bag.getUpdatedAt().toString(), "yes")));
        }
        return csv.toString();
    }

    private String paymentsReport(LocalDate start, LocalDate end) {
        StringBuilder csv = new StringBuilder(
                "payment_id,booking,provider,status,currency,amount_minor,external_ref,created_at\n");
        for (PaymentTransaction tx : payments.findAllByOrderByCreatedAtDesc()) {
            if (!inRange(tx.getCreatedAt().atZone(DAR).toLocalDate(), start, end)) {
                continue;
            }
            csv.append(row(List.of(
                    String.valueOf(tx.getId()),
                    tx.getBooking() == null ? "" : tx.getBooking().getBookingNumber(),
                    blankTo(tx.getProvider(), ""),
                    blankTo(tx.getStatus(), ""),
                    blankTo(tx.getCurrency(), ""),
                    String.valueOf(tx.getAmountMinor()),
                    tx.getExternalRef() == null ? "" : tx.getExternalRef(),
                    tx.getCreatedAt().toString()
            )));
        }
        return csv.toString();
    }

    private String partnersReport(LocalDate start, LocalDate end) {
        StringBuilder csv = new StringBuilder(
                "partner,bookings,paid_bookings,revenue_minor,currency\n");
        Map<String, long[]> rows = new LinkedHashMap<>();
        Map<Long, Long> paidByBooking = payments.findAllByOrderByCreatedAtDesc().stream()
                .filter(this::isPaid)
                .filter(tx -> tx.getBooking() != null)
                .collect(Collectors.toMap(
                        tx -> tx.getBooking().getId(),
                        PaymentTransaction::getAmountMinor,
                        Long::sum,
                        LinkedHashMap::new
                ));
        String currency = "USD";
        for (Booking booking : bookings.findAll()) {
            if (!inRange(booking.getCreatedAt().atZone(DAR).toLocalDate(), start, end)) {
                continue;
            }
            if (booking.getPartner() == null) {
                continue;
            }
            Partner partner = booking.getPartner();
            String name = blankTo(partner.getDisplayName(), blankTo(partner.getLegalName(), "Partner " + partner.getId()));
            long[] agg = rows.computeIfAbsent(name, k -> new long[]{0L, 0L, 0L});
            agg[0]++;
            long paid = paidByBooking.getOrDefault(booking.getId(), 0L);
            if (paid > 0) {
                agg[1]++;
                agg[2] += paid;
            }
        }
        for (Map.Entry<String, long[]> entry : rows.entrySet()) {
            long[] agg = entry.getValue();
            csv.append(row(List.of(
                    entry.getKey(),
                    String.valueOf(agg[0]),
                    String.valueOf(agg[1]),
                    String.valueOf(agg[2]),
                    currency
            )));
        }
        return csv.toString();
    }

    private String custodyReport() {
        StringBuilder csv = new StringBuilder("status,bags\n");
        Map<String, Long> counts = bags.findAll().stream()
                .collect(Collectors.groupingBy(b -> b.getStatus().staffLabel(), LinkedHashMap::new, Collectors.counting()));
        for (Map.Entry<String, Long> entry : counts.entrySet()) {
            csv.append(row(List.of(entry.getKey(), String.valueOf(entry.getValue()))));
        }
        return csv.toString();
    }

    /** Bookings / paid conversion by channel, source, partner (BRD §09 / §23). */
    private String salesReport(LocalDate start, LocalDate end) {
        StringBuilder csv = new StringBuilder(
                "booking,channel,source,referral,partner_id,status,currency,paid_amount_minor,payment_status,provider,external_ref,created_at\n");
        for (Booking booking : bookings.findAll()) {
            if (!inRange(booking.getCreatedAt().atZone(DAR).toLocalDate(), start, end)) {
                continue;
            }
            PaymentTransaction paid = payments.findAllByOrderByCreatedAtDesc().stream()
                    .filter(tx -> tx.getBooking() != null && booking.getId().equals(tx.getBooking().getId()))
                    .filter(tx -> "SUCCEEDED".equals(tx.getStatus()) || "PARTIALLY_REFUNDED".equals(tx.getStatus())
                            || "REFUNDED".equals(tx.getStatus()))
                    .findFirst()
                    .orElse(null);
            csv.append(row(List.of(
                    booking.getBookingNumber(),
                    booking.getChannel() == null ? "" : booking.getChannel(),
                    booking.getAcquisitionSource() == null ? "" : booking.getAcquisitionSource(),
                    booking.getReferralCode() == null ? "" : booking.getReferralCode(),
                    booking.getPartner() == null ? "" : String.valueOf(booking.getPartner().getId()),
                    booking.getStatus(),
                    paid == null ? "" : paid.getCurrency(),
                    paid == null ? "0" : String.valueOf(paid.getAmountMinor()),
                    paid == null ? "" : paid.getStatus(),
                    paid == null ? "" : paid.getProvider(),
                    paid == null || paid.getExternalRef() == null ? "" : paid.getExternalRef(),
                    booking.getCreatedAt().toString()
            )));
        }
        return csv.toString();
    }

    private boolean inRange(LocalDate value, LocalDate start, LocalDate end) {
        if (start != null && value.isBefore(start)) {
            return false;
        }
        return end == null || !value.isAfter(end);
    }

    private boolean isPaid(PaymentTransaction tx) {
        String status = tx.getStatus() == null ? "" : tx.getStatus().trim().toUpperCase(Locale.ROOT);
        return "SUCCEEDED".equals(status) || "PARTIALLY_REFUNDED".equals(status) || "REFUNDED".equals(status);
    }

    private static String blankTo(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }

    private String row(List<String> cells) {
        StringBuilder line = new StringBuilder();
        for (int i = 0; i < cells.size(); i++) {
            if (i > 0) {
                line.append(',');
            }
            String value = cells.get(i) == null ? "" : cells.get(i);
            line.append('"').append(value.replace("\"", "\"\"")).append('"');
        }
        line.append('\n');
        return line.toString();
    }
}
