package tz.co.chambaka.glyt.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tz.co.chambaka.glyt.config.NotificationServiceProperties;
import tz.co.chambaka.glyt.support.TestFixtures;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Covers the disabled / empty-key / invalid-input guards with plain objects and the HTTP paths against an
 * in-process JDK {@link HttpServer} (no Mockito needed: the client builds its own RestClient).
 */
class SmsGatewayClientTest {

    private HttpServer server;
    private final AtomicReference<String> lastBody = new AtomicReference<>();
    private final AtomicReference<String> lastApiKey = new AtomicReference<>();
    private final AtomicReference<String> lastPath = new AtomicReference<>();
    private final AtomicInteger calls = new AtomicInteger();
    private volatile int status = 200;
    private volatile String responseBody = "{\"error\":false}";

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            calls.incrementAndGet();
            lastPath.set(exchange.getRequestURI().getPath());
            lastApiKey.set(exchange.getRequestHeaders().getFirst("X-API-Key"));
            lastBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] bytes = responseBody.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
            if (bytes.length > 0) {
                exchange.getResponseBody().write(bytes);
            }
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    private String baseUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    private SmsGatewayClient client(boolean enabled, String apiKey, String smsProvider) {
        return new SmsGatewayClient(TestFixtures.notificationProps(
                enabled, baseUrl() + "/", apiKey, smsProvider, "", null, null));
    }

    private JsonNode sentJson() throws IOException {
        return new ObjectMapper().readTree(lastBody.get());
    }

    // ---- guards ----

    @Test
    void disabledGatewayDoesNotCallTheNetwork() {
        SmsGatewayClient disabled = new SmsGatewayClient(TestFixtures.notificationDisabled());
        assertThat(disabled.queueSms("+255712345678", "hello", "s", "t", "k")).isFalse();
        assertThat(client(false, "key", "").queueSms("+255712345678", "hello", "s", "t", "k")).isFalse();
        assertThat(calls.get()).isZero();
    }

    @Test
    void emptyApiKeyDoesNotCallTheNetwork() {
        assertThat(client(true, "", "").queueSms("+255712345678", "hello", "s", "t", "k")).isFalse();
        assertThat(client(true, "   ", "").queueSms("+255712345678", "hello", "s", "t", "k")).isFalse();
        assertThat(client(true, null, "").queueSms("+255712345678", "hello", "s", "t", "k")).isFalse();
        assertThat(calls.get()).isZero();
    }

    @Test
    void invalidPhoneOrBlankBodyIsRejectedLocally() {
        SmsGatewayClient enabled = client(true, "key", "");
        assertThat(enabled.queueSms("not-a-phone", "hello", "s", "t", "k")).isFalse();
        assertThat(enabled.queueSms(null, "hello", "s", "t", "k")).isFalse();
        assertThat(enabled.queueSms("+255712345678", " ", "s", "t", "k")).isFalse();
        assertThat(enabled.queueSms("+255712345678", null, "s", "t", "k")).isFalse();
        assertThat(calls.get()).isZero();
    }

    @Test
    void emptySmsCredentialsDoesNotCallTheNetwork() {
        SmsGatewayClient noCreds = new SmsGatewayClient(TestFixtures.notificationProps(
                true, baseUrl(), "key", "beem", "",
                new NotificationServiceProperties.SmsCredentials("", "", ""),
                null));
        assertThat(noCreds.queueSms("+255712345678", "hello", null, null, null)).isFalse();
        assertThat(calls.get()).isZero();
    }

    @Test
    void defaultsAreAppliedByNotificationProperties() {
        NotificationServiceProperties defaults = new NotificationServiceProperties(
                true, " ", null, " ", null, null, null, null, null, null, null, 0);
        assertThat(defaults.baseUrl()).isEqualTo("http://localhost:7575");
        assertThat(defaults.apiKey()).isEmpty();
        assertThat(defaults.senderName()).isEqualTo("GOLYT");
        assertThat(defaults.fromEmail()).isEqualTo("info@golyt.co.tz");
        assertThat(defaults.fromName()).isEqualTo("GoLyt");
        assertThat(defaults.client()).isEqualTo("golyt");
        assertThat(defaults.smsProvider()).isEmpty();
        assertThat(defaults.emailProvider()).isEmpty();
        assertThat(new SmsGatewayClient(defaults).queueSms("0712345678", "hi", null, null, null)).isFalse();
    }

    // ---- HTTP ----

    @Test
    void successfulQueueSendsFullPayload() throws Exception {
        boolean queued = client(true, " secret ", " textify ").queueSms("0712 345 678", "hello", "Subject", "TAG", "idem-1");

        assertThat(queued).isTrue();
        assertThat(lastPath.get()).isEqualTo("/f1/queueNotification");
        assertThat(lastApiKey.get()).isEqualTo("secret");
        JsonNode json = sentJson();
        assertThat(json.get("type").asText()).isEqualTo("SMS");
        assertThat(json.get("to").asText()).isEqualTo("+255712345678");
        assertThat(json.get("body").asText()).isEqualTo("hello");
        assertThat(json.get("senderName").asText()).isEqualTo("GOLYT");
        assertThat(json.has("from")).isFalse();
        assertThat(json.has("fromName")).isFalse();
        assertThat(json.get("subject").asText()).isEqualTo("Subject");
        assertThat(json.get("tag").asText()).isEqualTo("TAG");
        assertThat(json.get("idempotencyKey").asText()).isEqualTo("idem-1");
        assertThat(json.get("provider").asText()).isEqualTo("textify");
        assertThat(json.get("client").asText()).isEqualTo("golyt");
        assertThat(json.path("credentials").path("apiKey").asText()).isEqualTo("sms-key");
        assertThat(json.path("credentials").path("secretKey").asText()).isEqualTo("sms-secret");
    }

    @Test
    void optionalFieldsAreOmittedWhenBlank() throws Exception {
        assertThat(client(true, "key", "").queueSms("+255712345678", "hello", " ", null, "")).isTrue();
        JsonNode json = sentJson();
        assertThat(json.has("subject")).isFalse();
        assertThat(json.has("tag")).isFalse();
        assertThat(json.has("idempotencyKey")).isFalse();
        assertThat(json.has("provider")).isFalse();
        assertThat(json.has("credentials")).isTrue();
    }

    @Test
    void longIdempotencyKeyIsTruncatedToOneHundredCharacters() throws Exception {
        String key = "k".repeat(150);
        assertThat(client(true, "key", "").queueSms("+255712345678", "hello", null, null, key)).isTrue();
        assertThat(sentJson().get("idempotencyKey").asText()).hasSize(100);
    }

    @Test
    void emptyResponseBodyCountsAsQueued() {
        responseBody = "";
        assertThat(client(true, "key", "").queueSms("+255712345678", "hello", null, null, null)).isTrue();
    }

    @Test
    void gatewayErrorFlagReturnsFalse() {
        responseBody = "{\"error\":true,\"errorMessage\":\"no credit\"}";
        assertThat(client(true, "key", "").queueSms("+255712345678", "hello", null, "TAG", null)).isFalse();
        assertThat(calls.get()).isEqualTo(1);
    }

    @Test
    void httpFailureReturnsFalse() {
        status = 500;
        responseBody = "{\"error\":\"boom\"}";
        assertThat(client(true, "key", "").queueSms("+255712345678", "hello", null, null, null)).isFalse();
    }

    @Test
    void unreachableGatewayReturnsFalse() {
        int port = server.getAddress().getPort();
        server.stop(0);
        SmsGatewayClient dead = new SmsGatewayClient(TestFixtures.notificationProps(
                true, "http://127.0.0.1:" + port, "key", "", "", null, null));
        assertThat(dead.queueSms("+255712345678", "hello", null, null, null)).isFalse();
    }

    @Test
    void queueEmailPostsEmailTypeWithSubject() throws Exception {
        assertThat(client(true, "secret", "").queueEmail(
                "traveller@example.com",
                "GoLyt password reset code",
                "Your code is A7K3M",
                "GOLYT_PASSWORD_RESET",
                "reset-1"
        )).isTrue();
        assertThat(calls.get()).isEqualTo(1);
        assertThat(lastPath.get()).isEqualTo("/f1/queueNotification");
        assertThat(lastApiKey.get()).isEqualTo("secret");
        JsonNode body = sentJson();
        assertThat(body.path("type").asText()).isEqualTo("EMAIL");
        assertThat(body.path("to").asText()).isEqualTo("traveller@example.com");
        assertThat(body.path("from").asText()).isEqualTo("info@golyt.co.tz");
        assertThat(body.path("fromName").asText()).isEqualTo("GoLyt");
        assertThat(body.has("senderName")).isFalse();
        assertThat(body.path("subject").asText()).isEqualTo("GoLyt password reset code");
        assertThat(body.path("body").asText()).contains("A7K3M");
        assertThat(body.path("tag").asText()).isEqualTo("GOLYT_PASSWORD_RESET");
        assertThat(body.path("idempotencyKey").asText()).isEqualTo("reset-1");
        assertThat(body.path("client").asText()).isEqualTo("golyt");
        assertThat(body.path("credentials").path("password").asText()).isEqualTo("mail-pass");
        assertThat(body.path("credentials").path("username").asText()).isEqualTo("api");
        assertThat(body.path("isHtml").isMissingNode() || body.path("isHtml").isNull()).isTrue();
    }

    @Test
    void queueEmailSetsIsHtmlForHtmlDocuments() throws Exception {
        assertThat(client(true, "secret", "").queueEmail(
                "partner@example.com",
                "Welcome",
                "<!DOCTYPE html><html><body><p>Hello</p></body></html>",
                "GOLYT_PARTNER_WELCOME",
                "welcome-1"
        )).isTrue();
        JsonNode body = sentJson();
        assertThat(body.path("isHtml").asBoolean()).isTrue();
        assertThat(body.path("body").asText()).startsWith("<!DOCTYPE html>");
    }

    @Test
    void queueEmailUsesEmailProviderWhenConfigured() throws Exception {
        SmsGatewayClient withEmailProvider = new SmsGatewayClient(TestFixtures.notificationProps(
                true, baseUrl(), "key", "beem", "smtp", null, null));
        assertThat(withEmailProvider.queueEmail("a@b.com", "Hi", "Body", null, null)).isTrue();
        assertThat(sentJson().path("provider").asText()).isEqualTo("smtp");
        assertThat(sentJson().path("from").asText()).isEqualTo("info@golyt.co.tz");
        assertThat(sentJson().path("fromName").asText()).isEqualTo("GoLyt");
        assertThat(sentJson().path("client").asText()).isEqualTo("golyt");
        assertThat(sentJson().path("credentials").path("password").asText()).isEqualTo("mail-pass");
    }

    @Test
    void queueSmsUsesSmsProviderWhenConfigured() throws Exception {
        SmsGatewayClient withSmsProvider = new SmsGatewayClient(TestFixtures.notificationProps(
                true, baseUrl(), "key", "log-sms", "mailtrap",
                new NotificationServiceProperties.SmsCredentials("", "", ""),
                null));
        assertThat(withSmsProvider.queueSms("+255712345678", "hello", null, null, null)).isTrue();
        assertThat(sentJson().path("provider").asText()).isEqualTo("log-sms");
        assertThat(sentJson().path("client").asText()).isEqualTo("golyt");
        assertThat(sentJson().path("credentials").path("apiKey").asText()).isEqualTo("log");
    }

    @Test
    void queueEmailRejectsInvalidInputLocally() {
        SmsGatewayClient enabled = client(true, "key", "");
        assertThat(enabled.queueEmail("not-an-email", "s", "b", null, null)).isFalse();
        assertThat(enabled.queueEmail("a@b.com", " ", "b", null, null)).isFalse();
        assertThat(enabled.queueEmail("a@b.com", "s", " ", null, null)).isFalse();
        assertThat(calls.get()).isZero();
    }

    @Test
    void emptyEmailCredentialsDoesNotCallTheNetwork() {
        SmsGatewayClient noCreds = new SmsGatewayClient(TestFixtures.notificationProps(
                true, baseUrl(), "key", "", "mailtrap", null,
                new NotificationServiceProperties.EmailCredentials("", "", "", "", "")));
        assertThat(noCreds.queueEmail("a@b.com", "Hi", "Body", null, null)).isFalse();
        assertThat(calls.get()).isZero();
    }

    @Test
    void queueEmailSendsOptionalSmtpCredentialFields() throws Exception {
        SmsGatewayClient client = new SmsGatewayClient(TestFixtures.notificationProps(
                true, baseUrl(), "key", "", "mailtrap", null,
                new NotificationServiceProperties.EmailCredentials(
                        "api", "secret", "smtp.example.com", "587", "true")));
        assertThat(client.queueEmail("a@b.com", "Hi", "Body", null, null)).isTrue();
        JsonNode creds = sentJson().path("credentials");
        assertThat(creds.path("username").asText()).isEqualTo("api");
        assertThat(creds.path("password").asText()).isEqualTo("secret");
        assertThat(creds.path("host").asText()).isEqualTo("smtp.example.com");
        assertThat(creds.path("port").asInt()).isEqualTo(587);
        assertThat(creds.path("startTls").asBoolean()).isTrue();
    }

    @Test
    void queueEmailIgnoresInvalidPort() throws Exception {
        SmsGatewayClient client = new SmsGatewayClient(TestFixtures.notificationProps(
                true, baseUrl(), "key", "", "mailtrap", null,
                new NotificationServiceProperties.EmailCredentials("api", "secret", "", "nope", "")));
        assertThat(client.queueEmail("a@b.com", "Hi", "Body", null, null)).isTrue();
        assertThat(sentJson().path("credentials").has("port")).isFalse();
    }

    @Test
    void queueSmsIncludesOptionalApiUrl() throws Exception {
        SmsGatewayClient client = new SmsGatewayClient(TestFixtures.notificationProps(
                true, baseUrl(), "key", "beem", "",
                new NotificationServiceProperties.SmsCredentials("k", "s", "https://sms.example/send"),
                null));
        assertThat(client.queueSms("+255712345678", "hello", null, null, null)).isTrue();
        assertThat(sentJson().path("credentials").path("apiUrl").asText()).isEqualTo("https://sms.example/send");
    }

    @Test
    void queueEmailUsesLogPlaceholderWhenLogEmailAndEmptyCreds() throws Exception {
        SmsGatewayClient client = new SmsGatewayClient(TestFixtures.notificationProps(
                true, baseUrl(), "key", "", "log-email", null,
                new NotificationServiceProperties.EmailCredentials("", "", "", "", "")));
        assertThat(client.queueEmail("a@b.com", "Hi", "Body", null, null)).isTrue();
        assertThat(sentJson().path("credentials").path("password").asText()).isEqualTo("log");
    }
}
