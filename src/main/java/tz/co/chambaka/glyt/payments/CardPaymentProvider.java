package tz.co.chambaka.glyt.payments;

import org.springframework.stereotype.Component;
import tz.co.chambaka.glyt.config.AppProperties;
import tz.co.chambaka.glyt.domain.PaymentTransaction;

import java.util.UUID;

/**
 * Card channel for traveller service fees (website + KIA desk).
 * Production target: CRDB Bank Lipa Hapa online payment gateway (Visa / Mastercard / etc.).
 * Sandbox keeps a local complete URL until CRDB merchant credentials are wired.
 */
@Component
public class CardPaymentProvider implements PaymentProvider {

    private final AppProperties properties;

    public CardPaymentProvider(AppProperties properties) {
        this.properties = properties;
    }

    @Override
    public String code() {
        return "CARD";
    }

    @Override
    public InitiateResult initiate(PaymentTransaction transaction) {
        String ref = "CD-" + UUID.randomUUID().toString().replace("-", "").substring(0, 16).toUpperCase();
        String processor = cardProcessor();
        String base = properties.payments().cardCheckoutBase();
        String checkout = base + "/complete?ref=" + ref + "&paymentId=" + transaction.getId();
        String payload = "{\"channel\":\"HOSTED_CHECKOUT\",\"provider\":\"" + processor
                + "\",\"ref\":\"" + ref + "\",\"sandbox\":" + properties.payments().sandbox() + "}";
        return new InitiateResult(ref, checkout, payload);
    }

    @Override
    public RefundResult refund(PaymentTransaction transaction, long amountMinor, String reason) {
        String ref = "CDR-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase();
        return new RefundResult(ref, "{\"refundRef\":\"" + ref + "\",\"amountMinor\":" + amountMinor
                + ",\"provider\":\"" + cardProcessor() + "\"}");
    }

    private String cardProcessor() {
        String configured = properties.payments().cardProcessor();
        if (configured == null || configured.isBlank()) {
            return "CRDB_LIPA_HAPA";
        }
        return configured.trim().toUpperCase();
    }
}
