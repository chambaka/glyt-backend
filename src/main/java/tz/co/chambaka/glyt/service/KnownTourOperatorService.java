package tz.co.chambaka.glyt.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tz.co.chambaka.glyt.domain.KnownTourOperator;
import tz.co.chambaka.glyt.domain.enums.Role;
import tz.co.chambaka.glyt.repo.KnownTourOperatorRepository;
import tz.co.chambaka.glyt.web.ApiException;
import tz.co.chambaka.glyt.web.dto.GlytDtos.KnownTourOperatorEnsure;
import tz.co.chambaka.glyt.web.dto.GlytDtos.KnownTourOperatorView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.KnownTourOperatorWrite;

import java.util.List;

@Service
public class KnownTourOperatorService {

    private final StaffContext staff;
    private final KnownTourOperatorRepository operators;
    private final Journal journal;

    public KnownTourOperatorService(StaffContext staff, KnownTourOperatorRepository operators, Journal journal) {
        this.staff = staff;
        this.operators = operators;
        this.journal = journal;
    }

    /** Public / booking dropdowns: active tour operators. */
    @Transactional(readOnly = true)
    public List<KnownTourOperatorView> listPublic() {
        return operators.findByActiveTrueOrderBySortOrderAscNameAsc().stream()
                .map(this::toView)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<KnownTourOperatorView> list(Boolean activeOnly) {
        staff.requireStaff();
        List<KnownTourOperator> rows = Boolean.TRUE.equals(activeOnly)
                ? operators.findByActiveTrueOrderBySortOrderAscNameAsc()
                : operators.findAllByOrderBySortOrderAscNameAsc();
        return rows.stream().map(this::toView).toList();
    }

    /**
     * Create-or-return for booking UIs. Any signed-in user (customer or staff) may add a missing operator.
     */
    @Transactional
    public KnownTourOperatorView ensure(KnownTourOperatorEnsure request) {
        staff.principal();
        String name = normalizeName(request.name());
        return operators.findByNameIgnoreCase(name)
                .map(existing -> {
                    if (!existing.isActive()) {
                        existing.setActive(true);
                        if (request.area() != null && !request.area().isBlank()) {
                            existing.setArea(request.area().trim());
                        }
                        operators.save(existing);
                    }
                    return toView(existing);
                })
                .orElseGet(() -> {
                    KnownTourOperator row = new KnownTourOperator();
                    row.setName(name);
                    row.setArea(Texts.optional(request.area()));
                    row.setActive(true);
                    row.setSortOrder(900);
                    operators.save(row);
                    if (staff.principal().role() != Role.CUSTOMER) {
                        journal.audit(
                                null,
                                staff.account(),
                                "OPS",
                                "tour operator added " + name,
                                null,
                                name
                        );
                    }
                    return toView(row);
                });
    }

    @Transactional
    public KnownTourOperatorView create(KnownTourOperatorWrite request) {
        staff.require(Role.ADMIN);
        String name = normalizeName(request.name());
        if (operators.findByNameIgnoreCase(name).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "That tour operator already exists.");
        }
        KnownTourOperator row = new KnownTourOperator();
        row.setName(name);
        row.setArea(Texts.optional(request.area()));
        row.setActive(request.active() == null || request.active());
        row.setSortOrder(request.sortOrder() == null ? 100 : request.sortOrder());
        operators.save(row);
        journal.audit(null, staff.account(), "OPS", "tour operator created " + name, null, name);
        return toView(row);
    }

    @Transactional
    public KnownTourOperatorView update(Long id, KnownTourOperatorWrite request) {
        staff.require(Role.ADMIN);
        KnownTourOperator row = operators.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Tour operator was not found."));
        if (request.name() != null && !request.name().isBlank()) {
            String name = normalizeName(request.name());
            operators.findByNameIgnoreCase(name).ifPresent(other -> {
                if (!other.getId().equals(row.getId())) {
                    throw new ApiException(HttpStatus.CONFLICT, "That tour operator already exists.");
                }
            });
            row.setName(name);
        }
        if (request.area() != null) {
            row.setArea(request.area().isBlank() ? null : request.area().trim());
        }
        if (request.active() != null) {
            row.setActive(request.active());
        }
        if (request.sortOrder() != null) {
            row.setSortOrder(request.sortOrder());
        }
        journal.audit(null, staff.account(), "OPS", "tour operator updated " + row.getName(), null, row.getName());
        return toView(row);
    }

    @Transactional
    public void delete(Long id) {
        staff.require(Role.ADMIN);
        KnownTourOperator row = operators.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Tour operator was not found."));
        String name = row.getName();
        operators.delete(row);
        journal.audit(null, staff.account(), "OPS", "tour operator deleted " + name, name, null);
    }

    private String normalizeName(String raw) {
        String name = Texts.required(raw, "Tour operator").trim().replaceAll("\\s+", " ");
        if (name.length() < 2 || name.length() > 160) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Tour operator name must be 2–160 characters.");
        }
        return name;
    }

    private KnownTourOperatorView toView(KnownTourOperator row) {
        String label = row.getArea() == null || row.getArea().isBlank()
                ? row.getName()
                : row.getName() + " — " + row.getArea();
        return new KnownTourOperatorView(
                row.getId(),
                row.getName(),
                row.getArea(),
                label,
                row.isActive(),
                row.getSortOrder()
        );
    }
}
