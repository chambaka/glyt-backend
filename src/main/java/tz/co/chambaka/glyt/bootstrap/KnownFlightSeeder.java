package tz.co.chambaka.glyt.bootstrap;

import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import tz.co.chambaka.glyt.domain.KnownFlight;
import tz.co.chambaka.glyt.domain.enums.FlightCorridor;
import tz.co.chambaka.glyt.repo.KnownFlightRepository;

/**
 * Seeds common international arrivals into Tanzania and domestic/regional flights to ZNZ.
 * Runs when the known_flights table is empty.
 */
@Component
@Order(25)
public class KnownFlightSeeder implements CommandLineRunner {

    private final KnownFlightRepository flights;

    public KnownFlightSeeder(KnownFlightRepository flights) {
        this.flights = flights;
    }

    @Override
    public void run(String... args) {
        if (flights.count() > 0) {
            return;
        }
        int order = 10;
        // International arrivals into TZ (JRO / DAR)
        order = intl("KQ 480", "KQ", "Nairobi → JRO", order);
        order = intl("KQ 482", "KQ", "Nairobi → JRO", order);
        order = intl("KQ 486", "KQ", "Nairobi → JRO", order);
        order = intl("KQ 602", "KQ", "Nairobi → DAR", order);
        order = intl("KQ 604", "KQ", "Nairobi → DAR", order);
        order = intl("QR 1361", "QR", "Doha → DAR", order);
        order = intl("QR 1369", "QR", "Doha → JRO", order);
        order = intl("EK 725", "EK", "Dubai → DAR", order);
        order = intl("EK 729", "EK", "Dubai → DAR", order);
        order = intl("ET 815", "ET", "Addis Ababa → JRO", order);
        order = intl("ET 817", "ET", "Addis Ababa → DAR", order);
        order = intl("TK 674", "TK", "Istanbul → DAR", order);
        order = intl("TK 676", "TK", "Istanbul → JRO", order);
        order = intl("BA 65", "BA", "London → DAR", order);
        order = intl("KL 567", "KL", "Amsterdam → DAR / JRO", order);
        order = intl("LX 292", "LX", "Zurich → DAR", order);
        order = intl("LX 294", "LX", "Zurich → JRO", order);
        order = intl("OS 369", "OS", "Vienna → DAR / JRO", order);
        order = intl("WB 412", "WB", "Kigali → JRO", order);
        order = intl("UR 200", "UR", "Entebbe → DAR", order);
        order = intl("SA 188", "SA", "Johannesburg → DAR", order);
        order = intl("MS 841", "MS", "Cairo → DAR", order);
        order = intl("DE 2286", "DE", "Frankfurt → JRO", order);
        order = intl("WK 452", "WK", "Zurich → JRO", order);

        // Domestic / regional into Zanzibar
        order = znz("PW 714", "PW", "DAR / JRO → ZNZ", order);
        order = znz("PW 716", "PW", "DAR / JRO → ZNZ", order);
        order = znz("PW 718", "PW", "DAR / JRO → ZNZ", order);
        order = znz("PW 722", "PW", "DAR / JRO → ZNZ", order);
        order = znz("TC 100", "TC", "DAR → ZNZ", order);
        order = znz("TC 102", "TC", "DAR → ZNZ", order);
        order = znz("TC 104", "TC", "JRO → ZNZ", order);
        order = znz("TC 108", "TC", "DAR → ZNZ", order);
        order = znz("CQ 101", "CQ", "DAR → ZNZ", order);
        order = znz("CQ 103", "CQ", "DAR → ZNZ", order);
        order = znz("CQ 201", "CQ", "JRO → ZNZ", order);
        order = znz("UI 301", "UI", "DAR → ZNZ", order);
        order = znz("UI 303", "UI", "JRO → ZNZ", order);
        order = znz("YS 401", "YS", "DAR → ZNZ", order);
        order = znz("YS 403", "YS", "JRO → ZNZ", order);
        order = znz("B4 201", "B4", "DAR → ZNZ", order);
        order = znz("B4 203", "B4", "DAR → ZNZ", order);
        order = znz("TCA 501", "TCA", "DAR → ZNZ", order);
        znz("REG 601", "REG", "JRO → ZNZ", order);
    }

    private int intl(String code, String airline, String note, int sortOrder) {
        return add(FlightCorridor.INTERNATIONAL_ARRIVAL, code, airline, note, sortOrder);
    }

    private int znz(String code, String airline, String note, int sortOrder) {
        return add(FlightCorridor.ZNZ, code, airline, note, sortOrder);
    }

    private int add(FlightCorridor corridor, String code, String airline, String note, int sortOrder) {
        KnownFlight flight = new KnownFlight();
        flight.setCorridor(corridor);
        flight.setCode(code);
        flight.setAirlineCode(airline);
        flight.setRouteNote(note);
        flight.setActive(true);
        flight.setSortOrder(sortOrder);
        flights.save(flight);
        return sortOrder + 10;
    }
}
