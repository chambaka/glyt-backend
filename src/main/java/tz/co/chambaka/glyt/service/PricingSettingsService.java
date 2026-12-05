package tz.co.chambaka.glyt.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tz.co.chambaka.glyt.domain.PricingSettings;
import tz.co.chambaka.glyt.domain.enums.Role;
import tz.co.chambaka.glyt.repo.PricingSettingsRepository;
import tz.co.chambaka.glyt.web.ApiException;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PricingConfigView;
import tz.co.chambaka.glyt.web.dto.GlytDtos.PricingConfigWrite;
import tz.co.chambaka.glyt.web.dto.GlytDtos.RetailPriceView;

import java.time.Instant;
import java.util.Locale;

@Service
public class PricingSettingsService {

    private final PricingSettingsRepository settings;
    private final StaffContext staff;
    private final Journal journal;

    public PricingSettingsService(
            PricingSettingsRepository settings,
            StaffContext staff,
            Journal journal
    ) {
        this.settings = settings;
        this.staff = staff;
        this.journal = journal;
    }

    @Transactional
    public PricingSettings require() {
        return settings.findAll().stream().findFirst().orElseGet(this::seedDefaults);
    }

    @Transactional
    public RetailPriceView retailPrice() {
        PricingSettings row = require();
        return new RetailPriceView(
                row.getProductCode(),
                row.getProductName(),
                row.getProductDescription(),
                row.getCurrency(),
                row.getRetailAmountMinor(),
                row.getUnit()
        );
    }

    @Transactional
    public PricingConfigView getConfig() {
        staff.requireStaff();
        return toView(require());
    }

    @Transactional
    public PricingConfigView updateConfig(PricingConfigWrite request) {
        staff.require(Role.ADMIN);
        PricingSettings row = require();
        if (request.retailAmountMinor() != null) {
            if (request.retailAmountMinor() <= 0) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Retail amount must be positive.");
            }
            row.setRetailAmountMinor(request.retailAmountMinor());
        }
        if (request.wholesaleAmountMinor() != null) {
            if (request.wholesaleAmountMinor() <= 0) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Wholesale amount must be positive.");
            }
            row.setWholesaleAmountMinor(request.wholesaleAmountMinor());
        }
        if (request.walkInAmountMinor() != null) {
            if (request.walkInAmountMinor() <= 0) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Walk-in amount must be positive.");
            }
            row.setWalkInAmountMinor(request.walkInAmountMinor());
        }
        if (request.excessPerKgMinor() != null) {
            if (request.excessPerKgMinor() < 0) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Excess per kg cannot be negative.");
            }
            row.setExcessPerKgMinor(request.excessPerKgMinor());
        }
        if (request.currency() != null && !request.currency().isBlank()) {
            row.setCurrency(request.currency().trim().toUpperCase(Locale.ROOT));
        }
        if (request.unit() != null && !request.unit().isBlank()) {
            row.setUnit(request.unit().trim().toUpperCase(Locale.ROOT));
        }
        if (request.productCode() != null && !request.productCode().isBlank()) {
            row.setProductCode(request.productCode().trim());
        }
        if (request.productName() != null && !request.productName().isBlank()) {
            row.setProductName(request.productName().trim());
        }
        if (request.productDescription() != null) {
            row.setProductDescription(Texts.optional(request.productDescription()));
        }
        row.setUpdatedAt(Instant.now());
        settings.save(row);
        journal.audit(null, staff.account(), "OPS",
                "pricing updated retail=" + row.getRetailAmountMinor()
                        + " wholesale=" + row.getWholesaleAmountMinor()
                        + " walkIn=" + row.getWalkInAmountMinor()
                        + " excessPerKg=" + row.getExcessPerKgMinor()
                        + " " + row.getCurrency(),
                null, null);
        return toView(row);
    }

    private PricingSettings seedDefaults() {
        PricingSettings row = new PricingSettings();
        row.setUpdatedAt(Instant.now());
        return settings.save(row);
    }

    private static PricingConfigView toView(PricingSettings row) {
        return new PricingConfigView(
                row.getProductCode(),
                row.getProductName(),
                row.getProductDescription(),
                row.getCurrency(),
                row.getUnit(),
                row.getRetailAmountMinor(),
                row.getWholesaleAmountMinor(),
                row.getWalkInAmountMinor(),
                row.getExcessPerKgMinor(),
                row.getUpdatedAt() == null ? null : row.getUpdatedAt().toString()
        );
    }
}
