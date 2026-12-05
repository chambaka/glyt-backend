package tz.co.chambaka.glyt.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tz.co.chambaka.glyt.domain.Booking;
import tz.co.chambaka.glyt.domain.Quotation;
import tz.co.chambaka.glyt.repo.PaymentTransactionRepository;
import tz.co.chambaka.glyt.repo.QuotationRepository;
import tz.co.chambaka.glyt.web.ApiException;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Creates and tracks intake amendment top-up quotations (extra bags / overweight).
 */
@Service
public class IntakeTopUpService {

    private final QuotationRepository quotations;
    private final PricingSettingsService pricing;
    private final PaymentTransactionRepository payments;
    private final ObjectMapper json;

    public IntakeTopUpService(
            QuotationRepository quotations,
            PricingSettingsService pricing,
            PaymentTransactionRepository payments,
            ObjectMapper json
    ) {
        this.quotations = quotations;
        this.pricing = pricing;
        this.payments = payments;
        this.json = json;
    }

    @Transactional
    public Quotation requirePaidOrCreateExtraBagTopUp(Booking booking) {
        if (booking.isAmendmentApproved()) {
            return null;
        }
        if (topUpAlreadyPaid(booking)) {
            return null;
        }
        long unit = unitRateFromBooking(booking);
        return createOrReuseTopUp(booking, unit, 0L, "EXTRA_BAG", "Extra bag beyond quoted count");
    }

    @Transactional
    public Quotation requirePaidOrCreateOverweightTopUp(Booking booking, double weightKg) {
        if (booking.isAmendmentApproved()) {
            return null;
        }
        long excessKg = QuoteMath.excessKgForWeight(weightKg);
        if (excessKg <= 0) {
            return null;
        }
        if (topUpAlreadyPaid(booking)) {
            // A prior top-up may not cover this bag's excess; compare amounts loosely via hold reason.
            // For pilot: one open top-up quotation covers current hold; if paid, allow intake.
            return null;
        }
        var settings = pricing.require();
        long excessAmount = QuoteMath.excessAmountMinor(excessKg, settings.getExcessPerKgMinor());
        if (excessAmount <= 0) {
            return null;
        }
        return createOrReuseTopUp(booking, 0L, excessAmount, "OVERWEIGHT",
                "Overweight bag (" + weightKg + " kg); " + excessKg + " kg excess @ "
                        + settings.getExcessPerKgMinor() + " minor/kg");
    }

    public boolean topUpAlreadyPaid(Booking booking) {
        Quotation topUp = booking.getIntakeTopUpQuotation();
        if (topUp == null) {
            return false;
        }
        return payments.existsByQuotationIdAndStatus(topUp.getId(), "SUCCEEDED");
    }

    private Quotation createOrReuseTopUp(
            Booking booking,
            long extraBagUnitMinor,
            long excessAmountMinor,
            String reasonCode,
            String reasonLabel
    ) {
        long total = extraBagUnitMinor + excessAmountMinor;
        if (total <= 0) {
            return null;
        }
        Quotation existing = booking.getIntakeTopUpQuotation();
        if (existing != null
                && existing.getAmountMinor() == total
                && (existing.getExpiresAt() == null || existing.getExpiresAt().isAfter(Instant.now()))
                && !payments.existsByQuotationIdAndStatus(existing.getId(), "SUCCEEDED")) {
            booking.setIntakeHoldReason(reasonLabel + " — top-up quotation #" + existing.getId()
                    + " (" + existing.getCurrency() + " " + String.format("%.2f", existing.getAmountMinor() / 100.0) + ")");
            return existing;
        }

        var settings = pricing.require();
        Quotation quotation = new Quotation();
        quotation.setCurrency(settings.getCurrency());
        quotation.setAmountMinor(total);
        quotation.setBagCount(extraBagUnitMinor > 0 ? 1 : 0);
        quotation.setExpiresAt(Instant.now().plus(24, ChronoUnit.HOURS));
        Instant createdAt = Instant.now();
        quotation.setCreatedAt(createdAt);
        try {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("rateLabel", "INTAKE_TOP_UP");
            payload.put("reasonCode", reasonCode);
            payload.put("reasonLabel", reasonLabel);
            payload.put("extraBagUnitMinor", extraBagUnitMinor);
            payload.put("excessAmountMinor", excessAmountMinor);
            payload.put("totalAmountMinor", total);
            payload.put("currency", settings.getCurrency());
            payload.put("bookingId", booking.getId());
            payload.put("createdAt", createdAt.toString());
            quotation.setPayloadJson(json.writeValueAsString(payload));
        } catch (Exception ex) {
            quotation.setPayloadJson(null);
        }
        quotations.save(quotation);
        booking.setIntakeTopUpQuotation(quotation);
        booking.setIntakeHoldReason(reasonLabel + " — pay top-up quotation #" + quotation.getId()
                + " (" + quotation.getCurrency() + " " + String.format("%.2f", total / 100.0)
                + ") or Admin waive (amendmentApproved).");
        return quotation;
    }

    private long unitRateFromBooking(Booking booking) {
        Quotation original = booking.getQuotation();
        if (original != null && original.getPayloadJson() != null) {
            try {
                JsonNode node = json.readTree(original.getPayloadJson());
                if (node.has("unitRateMinor")) {
                    return node.get("unitRateMinor").asLong();
                }
                if (node.has("unitAmountMinor")) {
                    return node.get("unitAmountMinor").asLong();
                }
            } catch (Exception ignored) {
                // fall through
            }
        }
        var settings = pricing.require();
        if (booking.getPartner() != null
                && booking.getPartner().getWholesaleRateMinor() != null
                && booking.getPartner().getWholesaleRateMinor() > 0) {
            return booking.getPartner().getWholesaleRateMinor();
        }
        if ("WALK_IN".equalsIgnoreCase(booking.getChannel())) {
            return settings.getWalkInAmountMinor() > 0 ? settings.getWalkInAmountMinor() : settings.getRetailAmountMinor();
        }
        if ("PARTNER".equalsIgnoreCase(booking.getChannel())) {
            return settings.getWholesaleAmountMinor();
        }
        return settings.getRetailAmountMinor();
    }

    public void assertTopUpCleared(Booking booking) {
        if (booking.isAmendmentApproved()) {
            return;
        }
        Quotation topUp = booking.getIntakeTopUpQuotation();
        if (topUp == null) {
            return;
        }
        if (!payments.existsByQuotationIdAndStatus(topUp.getId(), "SUCCEEDED")) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    booking.getIntakeHoldReason() != null
                            ? booking.getIntakeHoldReason()
                            : "Intake top-up payment is required before continuing.");
        }
    }
}
