package tz.co.chambaka.glyt.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tz.co.chambaka.glyt.domain.KnownHotel;
import tz.co.chambaka.glyt.domain.enums.Role;
import tz.co.chambaka.glyt.repo.KnownHotelRepository;
import tz.co.chambaka.glyt.web.ApiException;
import tz.co.chambaka.glyt.web.dto.GlytDtos.KnownHotelEnsure;
import tz.co.chambaka.glyt.web.dto.GlytDtos.KnownHotelView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.KnownHotelWrite;

import java.util.List;

@Service
public class KnownHotelService {

    private final StaffContext staff;
    private final KnownHotelRepository hotels;
    private final Journal journal;

    public KnownHotelService(StaffContext staff, KnownHotelRepository hotels, Journal journal) {
        this.staff = staff;
        this.hotels = hotels;
        this.journal = journal;
    }

    /** Public / booking dropdowns: active Zanzibar hotels. */
    @Transactional(readOnly = true)
    public List<KnownHotelView> listPublic() {
        return hotels.findByActiveTrueOrderBySortOrderAscNameAsc().stream()
                .map(this::toView)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<KnownHotelView> list(Boolean activeOnly) {
        staff.requireStaff();
        List<KnownHotel> rows = Boolean.TRUE.equals(activeOnly)
                ? hotels.findByActiveTrueOrderBySortOrderAscNameAsc()
                : hotels.findAllByOrderBySortOrderAscNameAsc();
        return rows.stream().map(this::toView).toList();
    }

    /**
     * Create-or-return for booking UIs. Any signed-in user (customer or staff) may add a missing hotel.
     */
    @Transactional
    public KnownHotelView ensure(KnownHotelEnsure request) {
        staff.principal();
        String name = normalizeName(request.name());
        return hotels.findByNameIgnoreCase(name)
                .map(existing -> {
                    if (!existing.isActive()) {
                        existing.setActive(true);
                        if (request.area() != null && !request.area().isBlank()) {
                            existing.setArea(request.area().trim());
                        }
                        hotels.save(existing);
                    }
                    return toView(existing);
                })
                .orElseGet(() -> {
                    KnownHotel hotel = new KnownHotel();
                    hotel.setName(name);
                    hotel.setArea(Texts.optional(request.area()));
                    hotel.setActive(true);
                    hotel.setSortOrder(900);
                    hotels.save(hotel);
                    if (staff.principal().role() != Role.CUSTOMER) {
                        journal.audit(
                                null,
                                staff.account(),
                                "OPS",
                                "hotel added " + name,
                                null,
                                name
                        );
                    }
                    return toView(hotel);
                });
    }

    @Transactional
    public KnownHotelView create(KnownHotelWrite request) {
        staff.require(Role.ADMIN);
        String name = normalizeName(request.name());
        if (hotels.findByNameIgnoreCase(name).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "That hotel already exists.");
        }
        KnownHotel hotel = new KnownHotel();
        hotel.setName(name);
        hotel.setArea(Texts.optional(request.area()));
        hotel.setActive(request.active() == null || request.active());
        hotel.setSortOrder(request.sortOrder() == null ? 100 : request.sortOrder());
        hotels.save(hotel);
        journal.audit(null, staff.account(), "OPS", "hotel created " + name, null, name);
        return toView(hotel);
    }

    @Transactional
    public KnownHotelView update(Long id, KnownHotelWrite request) {
        staff.require(Role.ADMIN);
        KnownHotel hotel = hotels.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Hotel was not found."));
        if (request.name() != null && !request.name().isBlank()) {
            String name = normalizeName(request.name());
            hotels.findByNameIgnoreCase(name).ifPresent(other -> {
                if (!other.getId().equals(hotel.getId())) {
                    throw new ApiException(HttpStatus.CONFLICT, "That hotel already exists.");
                }
            });
            hotel.setName(name);
        }
        if (request.area() != null) {
            hotel.setArea(request.area().isBlank() ? null : request.area().trim());
        }
        if (request.active() != null) {
            hotel.setActive(request.active());
        }
        if (request.sortOrder() != null) {
            hotel.setSortOrder(request.sortOrder());
        }
        journal.audit(null, staff.account(), "OPS", "hotel updated " + hotel.getName(), null, hotel.getName());
        return toView(hotel);
    }

    @Transactional
    public void delete(Long id) {
        staff.require(Role.ADMIN);
        KnownHotel hotel = hotels.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Hotel was not found."));
        String name = hotel.getName();
        hotels.delete(hotel);
        journal.audit(null, staff.account(), "OPS", "hotel deleted " + name, name, null);
    }

    private String normalizeName(String raw) {
        String name = Texts.required(raw, "Hotel").trim().replaceAll("\\s+", " ");
        if (name.length() < 2 || name.length() > 160) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Hotel name must be 2–160 characters.");
        }
        // Title-ish: keep as entered after whitespace normalize; unique ignore-case.
        return name;
    }

    private KnownHotelView toView(KnownHotel hotel) {
        String label = hotel.getArea() == null || hotel.getArea().isBlank()
                ? hotel.getName()
                : hotel.getName() + " — " + hotel.getArea();
        return new KnownHotelView(
                hotel.getId(),
                hotel.getName(),
                hotel.getArea(),
                label,
                hotel.isActive(),
                hotel.getSortOrder()
        );
    }
}
