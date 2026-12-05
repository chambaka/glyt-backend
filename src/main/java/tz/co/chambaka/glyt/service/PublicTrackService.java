package tz.co.chambaka.glyt.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tz.co.chambaka.glyt.config.AppProperties;
import tz.co.chambaka.glyt.domain.Bag;
import tz.co.chambaka.glyt.domain.Booking;
import tz.co.chambaka.glyt.domain.Manifest;
import tz.co.chambaka.glyt.domain.enums.BagStatus;
import tz.co.chambaka.glyt.repo.BagRepository;
import tz.co.chambaka.glyt.web.ApiException;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PickupView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PublicTrack;
import tz.co.chambaka.glyt.web.dto.GlytDtos.TimelineStep;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * BRD public five events (Finance Payment Completed is internal only):
 * Collected → Departed → Received in Zanzibar → In Transit to Hotel → Delivered at Hotel.
 */
@Service
public class PublicTrackService {

    private static final ZoneId DAR = ZoneId.of("Africa/Dar_es_Salaam");
    private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm").withZone(DAR);

    private final BagRepository bags;
    private final AppProperties properties;

    public PublicTrackService(BagRepository bags, AppProperties properties) {
        this.bags = bags;
        this.properties = properties;
    }

    @Transactional(readOnly = true)
    public PublicTrack track(String code, String token) {
        Bag bag = bags.findByCodeIgnoreCase(code)
                .filter(found -> token != null && token.equals(found.trackingValue()))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "This tracking link is not valid."));
        int rank = bag.getStatus().rank();
        boolean collected = rank >= BagStatus.RECEIVED_KIA.rank();
        boolean departed = departed(bag);
        boolean receivedZnz = rank >= BagStatus.RECEIVED_ZNZ.rank();
        boolean inTransit = rank >= BagStatus.IN_TRANSIT_HOTEL.rank();
        boolean delivered = bag.getStatus() == BagStatus.DELIVERED_HOTEL
                || bag.getStatus() == BagStatus.COLLECTED
                || rank >= BagStatus.DELIVERED_HOTEL.rank();
        List<TimelineStep> timeline = List.of(
                step("Collected at Kilimanjaro", collected),
                step("Departed for Zanzibar", departed),
                step("Received in Zanzibar", receivedZnz),
                step("In Transit to Hotel", inTransit),
                step("Delivered at Hotel", delivered)
        );
        return new PublicTrack(
                bag.getCode(),
                bag.getStatus().customerLabel(),
                FORMAT.format(bag.getUpdatedAt()),
                timeline,
                deliveryView(bag)
        );
    }

    /**
     * Customer-facing delivery details point at the Zanzibar hotel on the booking.
     * Ops support phone/WhatsApp still come from configuration.
     */
    private PickupView deliveryView(Bag bag) {
        var ops = properties.ops();
        Booking booking = bag.getBooking();
        String hotel = booking != null && booking.getZanzibarHotel() != null && !booking.getZanzibarHotel().isBlank()
                ? booking.getZanzibarHotel().trim()
                : null;
        String name = hotel != null ? hotel : (ops.pickupName() != null && !ops.pickupName().isBlank()
                ? ops.pickupName()
                : "Zanzibar hotel on your booking");
        String place = hotel != null
                ? "Hotel delivery — Zanzibar"
                : (ops.pickupPlace() != null && !ops.pickupPlace().isBlank()
                        ? ops.pickupPlace()
                        : "Delivered to the Zanzibar hotel named on your booking");
        return new PickupView(name, place, ops.pickupHours(), ops.pickupPhone(), ops.pickupWhatsapp());
    }

    /**
     * Departure is confirmed on the manifest, or implied once the bag has been received in Zanzibar.
     * Airline handover alone does not complete the public Departed event.
     */
    private static boolean departed(Bag bag) {
        if (bag.getStatus().rank() >= BagStatus.RECEIVED_ZNZ.rank()) {
            return true;
        }
        Manifest manifest = bag.getManifest();
        return manifest != null && manifest.getDepartedAt() != null;
    }

    private TimelineStep step(String label, boolean done) {
        return new TimelineStep(label, done);
    }
}
