package tz.co.chambaka.glyt.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class EmailMessageComposerTest {

    private final EmailMessageComposer composer = new EmailMessageComposer(new ObjectMapper());

    @ParameterizedTest
    @CsvSource({
            "PASSWORD_RESET, GOLYT_PASSWORD_RESET",
            "PASSWORD_CHANGED, GOLYT_PASSWORD_CHANGED",
            "CUSTOMER_WELCOME, GOLYT_CUSTOMER_WELCOME",
            "PARTNER_WELCOME, GOLYT_PARTNER_WELCOME",
            "PARTNER_ACTIVATED, GOLYT_PARTNER_ACTIVATED",
            "BOOKING_CREATED, GOLYT_BOOKING_CREATED",
            "BOOKING_CANCELLED, GOLYT_BOOKING_CANCELLED",
            "SUPPORT_TICKET_CREATED, GOLYT_SUPPORT_TICKET",
            "LOST_AND_FOUND_SUBMITTED, GOLYT_LOST_AND_FOUND",
            "PAYMENT_RECEIPT, GOLYT_PAYMENT_RECEIPT",
            "PARTNER_PAYMENT_RECEIPT, GOLYT_PARTNER_PAYMENT_RECEIPT",
            "PAYMENT_REFUNDED, GOLYT_PAYMENT_REFUNDED",
            "BAG_READY, GOLYT_BAG_READY",
            "BAG_COLLECTED, GOLYT_BAG_COLLECTED",
            "BAG_DELIVERED_HOTEL, GOLYT_BAG_DELIVERED_HOTEL",
            "SHIPMENT_SUBMITTED, GOLYT_SHIPMENT_SUBMITTED",
            "SHIPMENT_PAYMENT_COMPLETED, GOLYT_SHIPMENT_PAYMENT_COMPLETED",
            "SHIPMENT_TOTALS_CHANGED, GOLYT_SHIPMENT_TOTALS_CHANGED"
    })
    void knownTemplatesCompose(String code, String tag) {
        var mail = composer.compose(code, """
                {
                  "name":"Ada",
                  "code":"A7K3M",
                  "hint":"Call support",
                  "bookingNumber":"B-1",
                  "ticketId":42,
                  "receiptNumber":"R-9",
                  "paymentId":"P-3",
                  "amountMinor":1500,
                  "bagCode":"BAG1",
                  "hotel":"Park Hyatt",
                  "trackUrl":"https://golyt.example/t/BAG1",
                  "shipmentCode":"SH-1",
                  "bagCount":2,
                  "totalWeightKg":18.5,
                  "previousBagCount":1,
                  "previousTotalWeightKg":10
                }
                """);
        assertThat(mail.tag()).isEqualTo(tag);
        assertThat(mail.subject()).isNotBlank();
        assertThat(mail.body()).contains("— GoLyt");
    }

    @Test
    void passwordResetIncludesCodeAndName() {
        var mail = composer.compose("PASSWORD_RESET", "{\"code\":\"A7K3M\",\"name\":\"Ada\"}");
        assertThat(mail.subject()).containsIgnoringCase("password reset");
        assertThat(mail.body()).contains("A7K3M").contains("Ada");
        assertThat(mail.tag()).isEqualTo("GOLYT_PASSWORD_RESET");
    }

    @Test
    void partnerWelcomeIncludesPortalAndLegalName() {
        var mail = composer.compose("PARTNER_WELCOME", """
                {
                  "name":"Desk",
                  "legalName":"Safari & Tours",
                  "portalUrl":"https://golyt.co.tz/#/partner",
                  "supportHint":" on +255 777 000 111"
                }
                """);
        assertThat(mail.subject()).isEqualTo("Welcome to GoLyt Business Partners");
        assertThat(mail.tag()).isEqualTo("GOLYT_PARTNER_WELCOME");
        assertThat(mail.body())
                .startsWith("<!DOCTYPE html>")
                .contains("Desk")
                .contains("Safari &amp; Tours")
                .contains("href=\"https://golyt.co.tz/#/partner\"")
                .contains("Open partner portal")
                .contains("Application received")
                .contains("on +255 777 000 111")
                .contains("cannot book travellers yet")
                .contains("— GoLyt");
    }

    @Test
    void partnerActivatedIncludesReferralCode() {
        var mail = composer.compose("PARTNER_ACTIVATED", """
                {
                  "name":"Desk",
                  "legalName":"Safari Tours",
                  "portalUrl":"https://golyt.co.tz/#/partner",
                  "referralCode":"SAFARI-1",
                  "supportHint":""
                }
                """);
        assertThat(mail.subject()).isEqualTo("Your GoLyt partner account is activated");
        assertThat(mail.tag()).isEqualTo("GOLYT_PARTNER_ACTIVATED");
        assertThat(mail.body())
                .startsWith("<!DOCTYPE html>")
                .contains("activated on GoLyt")
                .contains("SAFARI-1")
                .contains("Sign in to partner portal")
                .contains("href=\"https://golyt.co.tz/#/partner\"")
                .contains("Activated")
                .contains("full partner portal access")
                .contains("— GoLyt");
    }

    @Test
    void bagReadyIncludesTrackUrlWhenPresent() {
        var mail = composer.compose("BAG_READY", "{\"bagCode\":\"X1\",\"trackUrl\":\"https://t/x1\"}");
        assertThat(mail.body()).contains("Track: https://t/x1");
    }

    @Test
    void bagReadyOmitsTrackWhenMissing() {
        var mail = composer.compose("BAG_READY", "{\"bagCode\":\"X1\"}");
        assertThat(mail.body()).doesNotContain("Track:");
    }

    @Test
    void defaultsFillMissingPayloadFields() {
        var mail = composer.compose("PASSWORD_CHANGED", "{}");
        assertThat(mail.body()).contains("there").contains("contact GoLyt support");
    }

    @Test
    void invalidJsonIsWrappedAsRaw() {
        var mail = composer.compose("PASSWORD_RESET", "not-json");
        assertThat(mail.body()).contains("there");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"  ", "custom_thing"})
    void unknownOrBlankTemplateFallsBack(String code) {
        var mail = composer.compose(code, "{\"x\":1}");
        assertThat(mail.subject()).contains("GoLyt notification");
        assertThat(mail.body()).contains("GoLyt notification");
        assertThat(mail.tag()).startsWith("GOLYT_");
    }

    @Test
    void blankPayloadUsesEmptyObjectInFallback() {
        var mail = composer.compose("NOPE", " ");
        assertThat(mail.body()).contains("{}");
    }

    @Test
    void nonScalarJsonFieldsUseFallback() {
        var mail = composer.compose("BOOKING_CREATED", "{\"bookingNumber\":{\"nested\":true}}");
        assertThat(mail.subject()).isEqualTo("GoLyt booking ");
    }
}
