package tz.co.chambaka.glyt.payments;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import tz.co.chambaka.glyt.config.AppProperties;
import tz.co.chambaka.glyt.domain.PaymentTransaction;
import tz.co.chambaka.glyt.support.TestFixtures;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class CrdbLipaHapaClientTest {

    private final ObjectMapper json = new ObjectMapper();

    private static AppProperties payments(
            boolean sandbox,
            String webhookSecret,
            String merchantId,
            String accessKey,
            String profileId,
            String checkoutUrl,
            String processor
    ) {
        AppProperties base = TestFixtures.appProperties();
        return new AppProperties(
                base.jwt(), base.cors(), base.storage(), base.ops(), base.seed(), base.mail(),
                new AppProperties.Payments(
                        sandbox,
                        webhookSecret,
                        base.payments().mobileMoneyCheckoutBase(),
                        base.payments().cardCheckoutBase(),
                        processor,
                        merchantId,
                        accessKey,
                        profileId,
                        checkoutUrl
                )
        );
    }

    private static PaymentTransaction tx(long amountMinor, String currency) {
        PaymentTransaction tx = new PaymentTransaction();
        tx.setId(1L);
        tx.setAmountMinor(amountMinor);
        tx.setCurrency(currency);
        return tx;
    }

    @Test
    void isLiveConfiguredRequiresSandboxOffAndCredentials() {
        assertThat(new CrdbLipaHapaClient(payments(true, "s", "m", "a", "p", "https://pay", "CRDB"), json)
                .isLiveConfigured()).isFalse();
        assertThat(new CrdbLipaHapaClient(payments(false, "s", "", "a", "p", "https://pay", "CRDB"), json)
                .isLiveConfigured()).isFalse();
        assertThat(new CrdbLipaHapaClient(payments(false, "s", "m", "a", "p", "https://pay", "CRDB"), json)
                .isLiveConfigured()).isTrue();
    }

    @Test
    void checkoutHostFallsBackWhenBlank() {
        CrdbLipaHapaClient blank = new CrdbLipaHapaClient(
                payments(false, "s", "m", "a", "p", "  ", "CRDB"), json);
        assertThat(blank.checkoutHost()).isEqualTo("https://secureacceptance.cybersource.com/pay");

        CrdbLipaHapaClient configured = new CrdbLipaHapaClient(
                payments(false, "s", "m", "a", "p", " https://pay.example/crdb ", "CRDB"), json);
        assertThat(configured.checkoutHost()).isEqualTo("https://pay.example/crdb");
    }

    @Test
    void buildHostedCheckoutSignsFieldsAndDefaultsCurrency() {
        CrdbLipaHapaClient client = new CrdbLipaHapaClient(
                payments(false, "wh", "merchant-1", "access-key", "profile-1", "https://pay.example", "crdb_lipa_hapa"),
                json);

        CrdbLipaHapaClient.HostedCheckout checkout = client.buildHostedCheckout(tx(1250L, "  "), "REF-1");

        assertThat(checkout.checkoutUrl()).isEqualTo("https://pay.example");
        assertThat(checkout.signedFields())
                .containsEntry("access_key", "access-key")
                .containsEntry("profile_id", "profile-1")
                .containsEntry("amount", "12.50")
                .containsEntry("currency", "TZS")
                .containsEntry("reference_number", "REF-1")
                .containsKey("signature");
        assertThat(checkout.providerPayloadJson())
                .contains("\"provider\":\"CRDB_LIPA_HAPA\"")
                .contains("\"sandbox\":false")
                .contains("\"merchantId\":\"merchant-1\"");
        assertThat(client.processorLabel()).isEqualTo("CRDB_LIPA_HAPA");
    }

    @Test
    void verifyWebhookHmacUsesWebhookSecretThenAccessKey() throws Exception {
        CrdbLipaHapaClient withSecret = new CrdbLipaHapaClient(
                payments(false, "whsec", "m", "access", "p", "https://pay", "CRDB"), json);
        String payload = "{\"ok\":true}";
        String expected = hmacHex(payload, "whsec");
        assertThat(withSecret.verifyWebhookHmac(payload, expected)).isTrue();
        assertThat(withSecret.verifyWebhookHmac(payload, "deadbeef")).isFalse();
        assertThat(withSecret.verifyWebhookHmac(payload, null)).isFalse();
        assertThat(withSecret.verifyWebhookHmac(null, expected)).isFalse();

        CrdbLipaHapaClient fallback = new CrdbLipaHapaClient(
                payments(false, "  ", "m", "access", "p", "https://pay", "CRDB"), json);
        assertThat(fallback.verifyWebhookHmac(payload, hmacHex(payload, "access"))).isTrue();

        CrdbLipaHapaClient noKey = new CrdbLipaHapaClient(
                payments(false, "", "m", "", "p", "https://pay", "CRDB"), json);
        assertThat(noKey.verifyWebhookHmac(payload, "abc")).isFalse();
    }

    @Test
    void processorLabelFallsBackWhenBlank() {
        CrdbLipaHapaClient client = new CrdbLipaHapaClient(
                payments(true, "s", "", "", "", "https://pay", "  "), json);
        assertThat(client.processorLabel()).isEqualTo("CRDB_LIPA_HAPA");
    }

    @Test
    void formatAmountHandlesFractionsAndNegatives() {
        assertThat(CrdbLipaHapaClient.formatAmount(0)).isEqualTo("0.00");
        assertThat(CrdbLipaHapaClient.formatAmount(5)).isEqualTo("0.05");
        assertThat(CrdbLipaHapaClient.formatAmount(100)).isEqualTo("1.00");
        assertThat(CrdbLipaHapaClient.formatAmount(1250)).isEqualTo("12.50");
        assertThat(CrdbLipaHapaClient.formatAmount(-905)).isEqualTo("-9.05");
    }

    private static String hmacHex(String data, String secret) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        byte[] raw = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder(raw.length * 2);
        for (byte b : raw) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }
}
