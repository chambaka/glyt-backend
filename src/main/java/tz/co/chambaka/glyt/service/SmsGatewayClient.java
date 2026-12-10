package tz.co.chambaka.glyt.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import tz.co.chambaka.glyt.config.NotificationServiceProperties;
import tz.co.chambaka.glyt.config.NotificationServiceProperties.EmailCredentials;
import tz.co.chambaka.glyt.config.NotificationServiceProperties.SmsCredentials;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Dispatches SMS and EMAIL via chambaka-notification-service
 * ({@code POST /f1/queueNotification}), the same platform Soleil Nexus uses.
 */
@Component
public class SmsGatewayClient {

    private static final Logger log = LoggerFactory.getLogger(SmsGatewayClient.class);

    private final NotificationServiceProperties properties;
    private final RestClient restClient;

    public SmsGatewayClient(NotificationServiceProperties properties) {
        this.properties = properties;
        this.restClient = RestClient.builder()
                .baseUrl(properties.baseUrl().replaceAll("/$", ""))
                .build();
    }

    public boolean queueSms(String to, String body, String subject, String tag, String idempotencyKey) {
        if (!properties.canDispatch()) {
            if (!properties.enabled()) {
                log.debug("Notification gateway disabled; not queueing SMS to={}", to);
            } else {
                log.warn("app.notification.api-key is empty; SMS not queued for to={}", to);
            }
            return false;
        }
        String phone = PhoneNumbers.normalize(to);
        if (phone == null || !StringUtils.hasText(body)) {
            return false;
        }

        Map<String, Object> credentials = smsCredentialsPayload();
        if (credentials.isEmpty()) {
            log.warn("app.notification.sms-credentials is empty; SMS not queued for to={}", to);
            return false;
        }

        Map<String, Object> payload = basePayload("SMS", phone, body, subject, tag, idempotencyKey);
        payload.put("senderName", properties.senderName());
        if (StringUtils.hasText(properties.smsProvider())) {
            payload.put("provider", properties.smsProvider().trim());
        }
        payload.put("credentials", credentials);
        return post(payload, phone, tag, "SMS");
    }

    /**
     * Queues an EMAIL on chambaka-notification-service.
     * Remote API requires {@code subject}, {@code from}, and {@code fromName}.
     */
    public boolean queueEmail(String to, String subject, String body, String tag, String idempotencyKey) {
        if (!properties.canDispatch()) {
            if (!properties.enabled()) {
                log.debug("Notification gateway disabled; not queueing EMAIL to={}", to);
            } else {
                log.warn("app.notification.api-key is empty; EMAIL not queued for to={}", to);
            }
            return false;
        }
        String email = to == null ? "" : to.trim();
        if (!StringUtils.hasText(email) || !email.contains("@") || !StringUtils.hasText(body) || !StringUtils.hasText(subject)) {
            return false;
        }
        if (!StringUtils.hasText(properties.fromEmail()) || !properties.fromEmail().contains("@")) {
            log.warn("app.notification.from-email is missing/invalid; EMAIL not queued for to={}", to);
            return false;
        }
        if (!StringUtils.hasText(properties.fromName())) {
            log.warn("app.notification.from-name is blank; EMAIL not queued for to={}", to);
            return false;
        }

        Map<String, Object> credentials = emailCredentialsPayload();
        if (credentials.isEmpty()) {
            log.warn("app.notification.email-credentials is empty; EMAIL not queued for to={}", to);
            return false;
        }

        Map<String, Object> payload = basePayload("EMAIL", email, body, subject, tag, idempotencyKey);
        payload.put("from", properties.fromEmail().trim());
        payload.put("fromName", properties.fromName().trim());
        if (StringUtils.hasText(properties.emailProvider())) {
            payload.put("provider", properties.emailProvider().trim());
        }
        if (looksLikeHtml(body)) {
            payload.put("isHtml", true);
        }
        payload.put("credentials", credentials);
        return post(payload, email, tag, "EMAIL");
    }

    private static boolean looksLikeHtml(String body) {
        if (!StringUtils.hasText(body)) {
            return false;
        }
        String trimmed = body.stripLeading();
        return trimmed.regionMatches(true, 0, "<!DOCTYPE", 0, 9)
                || trimmed.regionMatches(true, 0, "<html", 0, 5);
    }

    private Map<String, Object> basePayload(
            String type,
            String to,
            String body,
            String subject,
            String tag,
            String idempotencyKey
    ) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("type", type);
        payload.put("to", to);
        payload.put("body", body);
        if (StringUtils.hasText(properties.client())) {
            payload.put("client", properties.client().trim());
        }
        if (StringUtils.hasText(subject)) {
            payload.put("subject", subject);
        }
        if (StringUtils.hasText(tag)) {
            payload.put("tag", tag);
        }
        if (StringUtils.hasText(idempotencyKey)) {
            payload.put("idempotencyKey", idempotencyKey.length() <= 100
                    ? idempotencyKey
                    : idempotencyKey.substring(0, 100));
        }
        return payload;
    }

    Map<String, Object> smsCredentialsPayload() {
        SmsCredentials creds = properties.smsCredentials();
        Map<String, Object> map = new LinkedHashMap<>();
        if (StringUtils.hasText(creds.apiKey())) {
            map.put("apiKey", creds.apiKey().trim());
        }
        if (StringUtils.hasText(creds.secretKey())) {
            map.put("secretKey", creds.secretKey().trim());
        }
        if (StringUtils.hasText(creds.apiUrl())) {
            map.put("apiUrl", creds.apiUrl().trim());
        }
        if (map.isEmpty() && isLogProvider(properties.smsProvider(), "log-sms")) {
            map.put("apiKey", "log");
        }
        return map;
    }

    Map<String, Object> emailCredentialsPayload() {
        EmailCredentials creds = properties.emailCredentials();
        Map<String, Object> map = new LinkedHashMap<>();
        if (StringUtils.hasText(creds.username())) {
            map.put("username", creds.username().trim());
        }
        if (StringUtils.hasText(creds.password())) {
            map.put("password", creds.password().trim());
        }
        if (StringUtils.hasText(creds.host())) {
            map.put("host", creds.host().trim());
        }
        if (StringUtils.hasText(creds.port())) {
            try {
                map.put("port", Integer.parseInt(creds.port().trim()));
            } catch (NumberFormatException ignored) {
                log.warn("Ignoring invalid app.notification.email-credentials.port={}", creds.port());
            }
        }
        if (StringUtils.hasText(creds.startTls())) {
            map.put("startTls", Boolean.parseBoolean(creds.startTls().trim()));
        }
        if (map.isEmpty() && isLogProvider(properties.emailProvider(), "log-email")) {
            map.put("password", "log");
        }
        return map;
    }

    private static boolean isLogProvider(String configured, String logId) {
        if (!StringUtils.hasText(configured)) {
            return false;
        }
        return logId.equals(configured.trim().toLowerCase(Locale.ROOT));
    }

    private boolean post(Map<String, Object> payload, String to, String tag, String channel) {
        try {
            Map<?, ?> response = restClient.post()
                    .uri("/f1/queueNotification")
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("X-API-Key", properties.apiKey().trim())
                    .body(payload)
                    .retrieve()
                    .body(Map.class);
            boolean error = response != null && Boolean.TRUE.equals(response.get("error"));
            if (error) {
                log.warn("{} queue rejected to={} tag={} message={}",
                        channel, to, tag, response.get("errorMessage"));
                return false;
            }
            log.info("{} queued remotely to={} tag={}", channel, to, tag);
            return true;
        } catch (Exception ex) {
            log.warn("{} queue failed to={} tag={}: {}", channel, to, tag, ex.getMessage());
            return false;
        }
    }
}
