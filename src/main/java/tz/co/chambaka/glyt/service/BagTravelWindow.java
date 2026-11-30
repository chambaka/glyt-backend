package tz.co.chambaka.glyt.service;

import org.springframework.http.HttpStatus;
import tz.co.chambaka.glyt.domain.Booking;
import tz.co.chambaka.glyt.web.ApiException;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Bag airline travel window relative to the customer's Zanzibar stay.
 * D = zanzibarTravelDate, E = zanzibarDepartureDate.
 * Allowed manifest dates: [D+1, min(D+2, E-1)].
 */
public final class BagTravelWindow {

    private static final DateTimeFormatter DISPLAY = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.UK);

    private BagTravelWindow() {}

    public record Window(LocalDate earliest, LocalDate latest) {
        public boolean contains(LocalDate date) {
            return date != null && !date.isBefore(earliest) && !date.isAfter(latest);
        }

        public String displayRange() {
            return DISPLAY.format(earliest) + "–" + DISPLAY.format(latest);
        }

        public String earliestIso() {
            return earliest.toString();
        }

        public String latestIso() {
            return latest.toString();
        }
    }

    /** Validate and set KIA / ZNZ travel / ZNZ departure on a booking. */
    public static void applyStayDates(Booking booking, String kiaArrivalDate, String zanzibarTravelDate, String zanzibarDepartureDate) {
        String kia = Texts.date(kiaArrivalDate, "KIA arrival date");
        String travel = Texts.date(zanzibarTravelDate, "Zanzibar travel date");
        String departure = Texts.date(zanzibarDepartureDate, "Zanzibar departure date");

        LocalDate kiaDay = LocalDate.parse(kia);
        LocalDate d = LocalDate.parse(travel);
        LocalDate e = LocalDate.parse(departure);

        if (d.isBefore(kiaDay)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Zanzibar travel date cannot be before KIA arrival date.");
        }
        if (e.isBefore(d.plusDays(2))) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "Zanzibar departure must be at least 2 days after Zanzibar travel date so bags can transfer on day D+1 or D+2."
            );
        }

        booking.setKiaArrivalDate(kia);
        booking.setZanzibarTravelDate(travel);
        booking.setZanzibarDepartureDate(departure);
    }

    public static Window forBooking(Booking booking) {
        if (booking == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Bag has no booking; cannot verify travel window.");
        }
        if (booking.getZanzibarTravelDate() == null || booking.getZanzibarTravelDate().isBlank()
                || booking.getZanzibarDepartureDate() == null || booking.getZanzibarDepartureDate().isBlank()) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "Booking is missing Zanzibar travel or departure date; cannot place bags on a manifest."
            );
        }
        LocalDate d = LocalDate.parse(booking.getZanzibarTravelDate());
        LocalDate e = LocalDate.parse(booking.getZanzibarDepartureDate());
        LocalDate earliest = d.plusDays(1);
        LocalDate latest = min(d.plusDays(2), e.minusDays(1));
        if (latest.isBefore(earliest)) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "Booking stay is too short for bag transfer (need departure at least 2 days after Zanzibar travel)."
            );
        }
        return new Window(earliest, latest);
    }

    public static Window tryForBooking(Booking booking) {
        if (booking == null
                || booking.getZanzibarTravelDate() == null || booking.getZanzibarTravelDate().isBlank()
                || booking.getZanzibarDepartureDate() == null || booking.getZanzibarDepartureDate().isBlank()) {
            return null;
        }
        try {
            return forBooking(booking);
        } catch (RuntimeException ex) {
            return null;
        }
    }

    public static void assertManifestAllows(Booking booking, String bagCode, String manifestDateIso) {
        Window window = forBooking(booking);
        LocalDate manifestDay = LocalDate.parse(Texts.date(manifestDateIso, "Manifest date"));
        if (!window.contains(manifestDay)) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    bagCode + " bags may travel only on " + window.displayRange()
                            + " (day after ZNZ arrival through 2 days / before departure)."
            );
        }
    }

    private static LocalDate min(LocalDate a, LocalDate b) {
        return a.isBefore(b) ? a : b;
    }
}
