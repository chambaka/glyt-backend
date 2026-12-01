package tz.co.chambaka.glyt.payments;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import tz.co.chambaka.glyt.config.AppProperties;
import tz.co.chambaka.glyt.domain.PaymentTransaction;
import tz.co.chambaka.glyt.payments.PaymentProvider.InitiateResult;
import tz.co.chambaka.glyt.payments.PaymentProvider.RefundResult;
import tz.co.chambaka.glyt.support.TestFixtures;

import static org.assertj.core.api.Assertions.assertThat;

class CardPaymentProviderTest {

    private final AppProperties properties = TestFixtures.appProperties();
    private final ObjectMapper json = new ObjectMapper();
    private final CrdbLipaHapaClient crdb = new CrdbLipaHapaClient(properties, json);
    private final CardPaymentProvider provider = new CardPaymentProvider(properties, crdb);

    private static PaymentTransaction tx(long id) {
        PaymentTransaction tx = new PaymentTransaction();
        tx.setId(id);
        tx.setAmountMinor(25_000L);
        tx.setCurrency("TZS");
        return tx;
    }

    @Test
    void codeIsCard() {
        assertThat(provider.code()).isEqualTo("CARD");
    }

    @Test
    void initiateBuildsReferenceCheckoutUrlAndPayload() {
        InitiateResult result = provider.initiate(tx(55));

        assertThat(result.externalRef()).matches("CD-[0-9A-F]{16}");
        assertThat(result.checkoutUrl())
                .isEqualTo(properties.payments().cardCheckoutBase()
                        + "/complete?ref=" + result.externalRef() + "&paymentId=55");
        assertThat(result.providerPayloadJson())
                .contains("\"channel\":\"HOSTED_CHECKOUT\"")
                .contains("\"provider\":\"CRDB_LIPA_HAPA\"")
                .contains("\"sandbox\":true")
                .contains("\"ref\":\"" + result.externalRef() + "\"");
    }

    @Test
    void initiateGeneratesUniqueReferences() {
        assertThat(provider.initiate(tx(1)).externalRef()).isNotEqualTo(provider.initiate(tx(1)).externalRef());
    }

    @Test
    void initiateUsesCardCheckoutBaseNotMobileBase() {
        AppProperties custom = new AppProperties(
                properties.jwt(), properties.cors(), properties.storage(), properties.ops(), properties.seed(), properties.mail(),
                new AppProperties.Payments(true, "s", "http://mm.example", "http://card.example", "CRDB_LIPA_HAPA",
                        "", "", "", "https://secureacceptance.cybersource.com/pay"));

        InitiateResult result = new CardPaymentProvider(custom, new CrdbLipaHapaClient(custom, json)).initiate(tx(9));

        assertThat(result.checkoutUrl()).startsWith("http://card.example/complete?ref=CD-").endsWith("&paymentId=9");
    }

    @Test
    void initiateLivePointsAtCrdbCheckoutUrlWithoutSandboxFlag() {
        AppProperties live = new AppProperties(
                properties.jwt(), properties.cors(), properties.storage(), properties.ops(), properties.seed(), properties.mail(),
                new AppProperties.Payments(
                        false,
                        "whsec",
                        "http://mm.example",
                        "http://card.example",
                        "CRDB_LIPA_HAPA",
                        "merchant-1",
                        "access-key-1",
                        "profile-1",
                        "https://pay.example.crdb/checkout"
                ));
        CardPaymentProvider liveProvider = new CardPaymentProvider(live, new CrdbLipaHapaClient(live, json));

        InitiateResult result = liveProvider.initiate(tx(42));

        assertThat(result.checkoutUrl()).isEqualTo("https://pay.example.crdb/checkout");
        assertThat(result.providerPayloadJson())
                .contains("\"sandbox\":false")
                .contains("\"provider\":\"CRDB_LIPA_HAPA\"")
                .contains("\"merchantId\":\"merchant-1\"")
                .contains("\"access_key\":\"access-key-1\"")
                .contains("\"profile_id\":\"profile-1\"")
                .contains("\"transaction_type\":\"sale\"")
                .contains("\"signature\":");
        assertThat(result.providerPayloadJson()).doesNotContain("\"sandbox\":true");
    }

    @Test
    void initiateFallsBackToSandboxWhenCredentialsBlankEvenIfSandboxFalse() {
        AppProperties noCreds = new AppProperties(
                properties.jwt(), properties.cors(), properties.storage(), properties.ops(), properties.seed(), properties.mail(),
                new AppProperties.Payments(false, "s", "http://mm.example", "http://card.example", "CRDB_LIPA_HAPA",
                        "", "", "", "https://pay.example.crdb/checkout"));

        InitiateResult result = new CardPaymentProvider(noCreds, new CrdbLipaHapaClient(noCreds, json)).initiate(tx(3));

        assertThat(result.checkoutUrl()).startsWith("http://card.example/complete?");
        assertThat(result.checkoutUrl()).doesNotStartWith("https://pay.example.crdb/");
        assertThat(result.providerPayloadJson()).contains("\"sandbox\":true");
    }

    @Test
    void refundBuildsReferenceAndPayload() {
        RefundResult result = provider.refund(tx(1), 12_500L, "customer request");

        assertThat(result.externalRef()).matches("CDR-[0-9A-F]{12}");
        assertThat(result.providerPayloadJson())
                .isEqualTo("{\"refundRef\":\"" + result.externalRef()
                        + "\",\"amountMinor\":12500,\"provider\":\"CRDB_LIPA_HAPA\",\"intent\":true}");
    }

    @Test
    void refundHandlesZeroAmountAndNullReason() {
        RefundResult result = provider.refund(tx(1), 0L, null);

        assertThat(result.providerPayloadJson()).contains("\"amountMinor\":0");
    }

    @Test
    void implementsPaymentProvider() {
        assertThat(provider).isInstanceOf(PaymentProvider.class);
    }
}
