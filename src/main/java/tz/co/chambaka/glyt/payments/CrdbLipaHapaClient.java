package tz.co.chambaka.glyt.payments;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;
import tz.co.chambaka.glyt.config.AppProperties;
import tz.co.chambaka.glyt.domain.PaymentTransaction;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * CRDB Lipa Hapa (CyberSource Secure Acceptance) hosted-checkout scaffolding.
 * <p>
 * When {@code app.payments.sandbox=true} or merchant credentials are blank, callers
 * should keep using the local sandbox complete URL. When sandbox is off and
 * merchantId / accessKey / profileId are set, this client builds a signed field map
 * for CyberSource Hosted Checkout and points {@code checkoutUrl} at
 * {@code app.payments.crdb-checkout-url}.
 * <p>
 * Merchant pack (live keys + confirmed profile) is not required for compile/runtime
 * scaffolding — go-live is mostly config once credentials arrive.
 */
@Component
public class CrdbLipaHapaClient {

    private static final DateTimeFormatter SIGNED_DATE_TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'").withZone(ZoneOffset.UTC);

    private final AppProperties properties;
    private final ObjectMapper json;

    public CrdbLipaHapaClient(AppProperties properties, ObjectMapper json) {
        this.properties = properties;
        this.json = json;
    }

    /** Live hosted checkout when sandbox is off and CRDB credentials are present. */
    public boolean isLiveConfigured() {
        AppProperties.Payments p = properties.payments();
        if (p.sandbox()) {
            return false;
        }
        return hasText(p.crdbMerchantId()) && hasText(p.crdbAccessKey()) && hasText(p.crdbProfileId());
    }

    public String checkoutHost() {
        String configured = properties.payments().crdbCheckoutUrl();
        if (configured == null || configured.isBlank()) {
            return "https://secureacceptance.cybersource.com/pay";
        }
        return configured.trim();
    }

    /**
     * Builds CyberSource-style Secure Acceptance signed fields and a JSON payload
     * (including provider {@code CRDB_LIPA_HAPA}) for storage on the payment row.
     */
    public HostedCheckout buildHostedCheckout(PaymentTransaction transaction, String externalRef) {
        AppProperties.Payments p = properties.payments();
        String accessKey = p.crdbAccessKey().trim();
        String profileId = p.crdbProfileId().trim();
        String merchantId = p.crdbMerchantId().trim();
        String transactionUuid = UUID.randomUUID().toString();
        String signedDateTime = SIGNED_DATE_TIME.format(Instant.now());
        String amount = formatAmount(transaction.getAmountMinor());
        String currency = transaction.getCurrency() == null || transaction.getCurrency().isBlank()
                ? "TZS"
                : transaction.getCurrency().trim().toUpperCase();

        // Order of signed_field_names must match the HMAC data string order.
        String signedFieldNames = String.join(",",
                "access_key",
                "profile_id",
                "transaction_uuid",
                "signed_field_names",
                "unsigned_field_names",
                "signed_date_time",
                "locale",
                "transaction_type",
                "reference_number",
                "amount",
                "currency"
        );
        String unsignedFieldNames = "";

        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("access_key", accessKey);
        fields.put("profile_id", profileId);
        fields.put("transaction_uuid", transactionUuid);
        fields.put("signed_field_names", signedFieldNames);
        fields.put("unsigned_field_names", unsignedFieldNames);
        fields.put("signed_date_time", signedDateTime);
        fields.put("locale", "en");
        fields.put("transaction_type", "sale");
        fields.put("reference_number", externalRef);
        fields.put("amount", amount);
        fields.put("currency", currency);

        String signature = sign(fields, signedFieldNames, accessKey);
        fields.put("signature", signature);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("channel", "HOSTED_CHECKOUT");
        payload.put("provider", processorLabel());
        payload.put("sandbox", false);
        payload.put("ref", externalRef);
        payload.put("merchantId", merchantId);
        payload.put("checkoutUrl", checkoutHost());
        payload.put("signedFields", fields);

        return new HostedCheckout(checkoutHost(), writeJson(payload), fields);
    }

    /**
     * Live webhook signature check (HMAC-SHA256, hex). Prefer {@code webhookSecret};
     * fall back to {@code crdbAccessKey}. Sandbox continues to use the plain
     * {@code X-GoLyt-Webhook-Secret} header comparison in {@code PaymentService}.
     */
    public boolean verifyWebhookHmac(String payload, String signatureHex) {
        if (signatureHex == null || signatureHex.isBlank() || payload == null) {
            return false;
        }
        AppProperties.Payments p = properties.payments();
        String key = hasText(p.webhookSecret()) ? p.webhookSecret().trim()
                : (hasText(p.crdbAccessKey()) ? p.crdbAccessKey().trim() : null);
        if (key == null) {
            return false;
        }
        String expected = hmacSha256Hex(payload, key);
        return expected.equalsIgnoreCase(signatureHex.trim());
    }

    public String processorLabel() {
        String configured = properties.payments().cardProcessor();
        if (configured == null || configured.isBlank()) {
            return "CRDB_LIPA_HAPA";
        }
        return configured.trim().toUpperCase();
    }

    private static String sign(Map<String, String> fields, String signedFieldNames, String secret) {
        String data = java.util.Arrays.stream(signedFieldNames.split(","))
                .map(String::trim)
                .filter(name -> !name.isEmpty())
                .map(name -> name + "=" + fields.getOrDefault(name, ""))
                .collect(Collectors.joining(","));
        return hmacSha256Base64(data, secret);
    }

    private static String hmacSha256Base64(String data, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return Base64.getEncoder().encodeToString(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to sign CRDB Secure Acceptance fields", ex);
        }
    }

    private static String hmacSha256Hex(String data, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] raw = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(raw.length * 2);
            for (byte b : raw) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to verify CRDB webhook HMAC", ex);
        }
    }

    /** Minor units → major units with two decimal places (CyberSource amount format). */
    static String formatAmount(long amountMinor) {
        long abs = Math.abs(amountMinor);
        long major = abs / 100;
        long fraction = abs % 100;
        String body = major + "." + (fraction < 10 ? "0" : "") + fraction;
        return amountMinor < 0 ? "-" + body : body;
    }

    private String writeJson(Map<String, Object> payload) {
        try {
            return json.writeValueAsString(payload);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Unable to serialise CRDB checkout payload", ex);
        }
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    public record HostedCheckout(String checkoutUrl, String providerPayloadJson, Map<String, String> signedFields) {}
}
