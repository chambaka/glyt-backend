package tz.co.chambaka.glyt.payments;

import org.springframework.stereotype.Component;
import tz.co.chambaka.glyt.config.AppProperties;
import tz.co.chambaka.glyt.domain.PaymentTransaction;

import java.util.UUID;

/**
 * Card channel for traveller service fees (website + KIA desk).
 * Production target: CRDB Bank Lipa Hapa online payment gateway (Visa / Mastercard / etc.).
 * Sandbox (or blank merchant credentials) keeps a local complete URL until CRDB merchant
 * credentials are wired; live mode uses {@link CrdbLipaHapaClient}.
 */
@Component
public class CardPaymentProvider implements PaymentProvider {

    private final AppProperties properties;
    private final CrdbLipaHapaClient crdb;

    public CardPaymentProvider(AppProperties properties, CrdbLipaHapaClient crdb) {
        this.properties = properties;
        this.crdb = crdb;
    }

    @Override
    public String code() {
        return "CARD";
    }

    @Override
    public InitiateResult initiate(PaymentTransaction transaction) {
        String ref = "CD-" + UUID.randomUUID().toString().replace("-", "").substring(0, 16).toUpperCase();
        String processor = crdb.processorLabel();

        if (crdb.isLiveConfigured()) {
            CrdbLipaHapaClient.HostedCheckout hosted = crdb.buildHostedCheckout(transaction, ref);
            return new InitiateResult(ref, hosted.checkoutUrl(), hosted.providerPayloadJson());
        }

        String base = properties.payments().cardCheckoutBase();
        String checkout = base + "/complete?ref=" + ref + "&paymentId=" + transaction.getId();
        String payload = "{\"channel\":\"HOSTED_CHECKOUT\",\"provider\":\"" + processor
                + "\",\"ref\":\"" + ref + "\",\"sandbox\":true}";
        return new InitiateResult(ref, checkout, payload);
    }

    @Override
    public RefundResult refund(PaymentTransaction transaction, long amountMinor, String reason) {
        // Stub: record refund intent with CRDB provider label until merchant refund API is wired.
        String ref = "CDR-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase();
        return new RefundResult(ref, "{\"refundRef\":\"" + ref + "\",\"amountMinor\":" + amountMinor
                + ",\"provider\":\"" + crdb.processorLabel() + "\",\"intent\":true}");
    }
}
