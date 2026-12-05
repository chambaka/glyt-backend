package tz.co.chambaka.glyt.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import tz.co.chambaka.glyt.config.NotificationServiceProperties;

import java.util.LinkedHashMap;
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

        Map<String, Object> payload = basePayload("SMS", phone, body, subject, tag, idempotencyKey);
        payload.put("senderName", properties.senderName());
        payload.put("from", properties.senderName());
        if (StringUtils.hasText(properties.smsProvider())) {
            payload.put("provider", properties.smsProvider().trim());
        }
        return post(payload, phone, tag, "SMS");
    }

    /**
     * Queues an EMAIL on chambaka-notification-service. {@code subject} is required by the remote API.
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

        Map<String, Object> payload = basePayload("EMAIL", email, body, subject, tag, idempotencyKey);
        payload.put("senderName", properties.senderName());
        if (StringUtils.hasText(properties.emailProvider())) {
            payload.put("provider", properties.emailProvider().trim());
        }
        return post(payload, email, tag, "EMAIL");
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
