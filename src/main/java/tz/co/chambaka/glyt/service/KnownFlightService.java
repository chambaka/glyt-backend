package tz.co.chambaka.glyt.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tz.co.chambaka.glyt.domain.KnownFlight;
import tz.co.chambaka.glyt.domain.enums.FlightCorridor;
import tz.co.chambaka.glyt.domain.enums.Role;
import tz.co.chambaka.glyt.repo.KnownFlightRepository;
import tz.co.chambaka.glyt.web.ApiException;
import tz.co.chambaka.glyt.web.dto.GlytDtos.KnownFlightEnsure;
import tz.co.chambaka.glyt.web.dto.GlytDtos.KnownFlightView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.KnownFlightWrite;

import java.util.List;
import java.util.Locale;

@Service
public class KnownFlightService {

    private final StaffContext staff;
    private final KnownFlightRepository flights;
    private final Journal journal;

    public KnownFlightService(StaffContext staff, KnownFlightRepository flights, Journal journal) {
        this.staff = staff;
        this.flights = flights;
        this.journal = journal;
    }

    /** Public / booking dropdowns: active flights for one corridor. */
    @Transactional(readOnly = true)
    public List<KnownFlightView> listPublic(FlightCorridor corridor) {
        if (corridor == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Corridor is required.");
        }
        return flights.findByCorridorAndActiveTrueOrderBySortOrderAscCodeAsc(corridor).stream()
                .map(this::toView)
                .toList();
    }

    /** Staff admin list (optionally one corridor / active-only). */
    @Transactional(readOnly = true)
    public List<KnownFlightView> list(FlightCorridor corridor, Boolean activeOnly) {
        staff.requireStaff();
        List<KnownFlight> rows;
        if (corridor != null && Boolean.TRUE.equals(activeOnly)) {
            rows = flights.findByCorridorAndActiveTrueOrderBySortOrderAscCodeAsc(corridor);
        } else if (corridor != null) {
            rows = flights.findByCorridorOrderBySortOrderAscCodeAsc(corridor);
        } else if (Boolean.TRUE.equals(activeOnly)) {
            rows = flights.findByActiveTrueOrderByCorridorAscSortOrderAscCodeAsc();
        } else {
            rows = flights.findAllByOrderByCorridorAscSortOrderAscCodeAsc();
        }
        return rows.stream().map(this::toView).toList();
    }

    /**
     * Create-or-return for booking UIs. Any signed-in user (customer or staff) may add a missing flight.
     */
    @Transactional
    public KnownFlightView ensure(KnownFlightEnsure request) {
        staff.principal(); // must be authenticated
        FlightCorridor corridor = requireCorridor(request.corridor());
        String code = normalizeCode(request.code());
        return flights.findByCorridorAndCodeIgnoreCase(corridor, code)
                .map(existing -> {
                    if (!existing.isActive()) {
                        existing.setActive(true);
                        if (request.routeNote() != null && !request.routeNote().isBlank()) {
                            existing.setRouteNote(request.routeNote().trim());
                        }
                        flights.save(existing);
                    }
                    return toView(existing);
                })
                .orElseGet(() -> {
                    KnownFlight flight = new KnownFlight();
                    flight.setCorridor(corridor);
                    flight.setCode(code);
                    flight.setAirlineCode(airlineFromCode(code));
                    flight.setRouteNote(Texts.optional(request.routeNote()));
                    flight.setActive(true);
                    flight.setSortOrder(900);
                    flights.save(flight);
                    // Customers live in a separate account table — audit only for staff.
                    if (staff.principal().role() != Role.CUSTOMER) {
                        journal.audit(
                                null,
                                staff.account(),
                                "OPS",
                                "flight added " + corridor + " " + code,
                                null,
                                code
                        );
                    }
                    return toView(flight);
                });
    }

    @Transactional
    public KnownFlightView create(KnownFlightWrite request) {
        staff.require(Role.ADMIN);
        FlightCorridor corridor = requireCorridor(request.corridor());
        String code = normalizeCode(request.code());
        if (flights.findByCorridorAndCodeIgnoreCase(corridor, code).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "That flight already exists for this corridor.");
        }
        KnownFlight flight = new KnownFlight();
        flight.setCorridor(corridor);
        flight.setCode(code);
        flight.setAirlineCode(airlineOrFromCode(request.airlineCode(), code));
        flight.setRouteNote(Texts.optional(request.routeNote()));
        flight.setActive(request.active() == null || request.active());
        flight.setSortOrder(request.sortOrder() == null ? 100 : request.sortOrder());
        flights.save(flight);
        journal.audit(null, staff.account(), "OPS", "flight created " + code, null, corridor.name());
        return toView(flight);
    }

    @Transactional
    public KnownFlightView update(Long id, KnownFlightWrite request) {
        staff.require(Role.ADMIN);
        KnownFlight flight = flights.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Flight was not found."));
        if (request.routeNote() != null) {
            flight.setRouteNote(request.routeNote().isBlank() ? null : request.routeNote().trim());
        }
        if (request.airlineCode() != null) {
            flight.setAirlineCode(request.airlineCode().isBlank()
                    ? airlineFromCode(flight.getCode())
                    : request.airlineCode().trim().toUpperCase(Locale.ROOT));
        }
        if (request.active() != null) {
            flight.setActive(request.active());
        }
        if (request.sortOrder() != null) {
            flight.setSortOrder(request.sortOrder());
        }
        journal.audit(null, staff.account(), "OPS", "flight updated " + flight.getCode(), null, flight.getCorridor().name());
        return toView(flight);
    }

    @Transactional
    public void delete(Long id) {
        staff.require(Role.ADMIN);
        KnownFlight flight = flights.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Flight was not found."));
        String code = flight.getCode();
        flights.delete(flight);
        journal.audit(null, staff.account(), "OPS", "flight deleted " + code, code, null);
    }

    private FlightCorridor requireCorridor(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Corridor is required.");
        }
        try {
            return FlightCorridor.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Corridor must be INTERNATIONAL_ARRIVAL or ZNZ.");
        }
    }

    private String normalizeCode(String raw) {
        String code = Texts.required(raw, "Flight").trim().toUpperCase(Locale.ROOT).replaceAll("\\s+", " ");
        if (code.length() < 2 || code.length() > 16) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Flight code must be 2–16 characters.");
        }
        return code;
    }

    private String airlineFromCode(String code) {
        int space = code.indexOf(' ');
        String prefix = space > 0 ? code.substring(0, space) : code.replaceAll("\\d.*", "");
        if (prefix.isBlank() || prefix.length() > 8) {
            return null;
        }
        return prefix;
    }

    private String airlineOrFromCode(String airline, String code) {
        if (airline != null && !airline.isBlank()) {
            return airline.trim().toUpperCase(Locale.ROOT);
        }
        return airlineFromCode(code);
    }

    private KnownFlightView toView(KnownFlight flight) {
        String label = flight.getRouteNote() == null || flight.getRouteNote().isBlank()
                ? flight.getCode()
                : flight.getCode() + " — " + flight.getRouteNote();
        return new KnownFlightView(
                flight.getId(),
                flight.getCode(),
                flight.getCorridor().name(),
                flight.getRouteNote(),
                flight.getAirlineCode(),
                label,
                flight.isActive(),
                flight.getSortOrder()
        );
    }
}
