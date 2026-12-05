package tz.co.chambaka.glyt.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.notification")
public record NotificationServiceProperties(
        boolean enabled,
        String baseUrl,
        String apiKey,
        String senderName,
        /** Calling app id sent as {@code client} (e.g. golyt). */
        String client,
        /** Optional SMS provider id (empty → service sms-default). */
        String smsProvider,
        /** Optional EMAIL provider id (empty → service email-default). */
        String emailProvider,
        /** How often the outbox drain runs when scheduling is on. */
        long pollIntervalMs
) {
    public NotificationServiceProperties {
        if (baseUrl == null || baseUrl.isBlank()) {
            baseUrl = "http://localhost:7575";
        }
        if (apiKey == null) {
            apiKey = "";
        }
        if (senderName == null || senderName.isBlank()) {
            senderName = "GOLYT";
        }
        if (client == null || client.isBlank()) {
            client = "golyt";
        }
        if (smsProvider == null) {
            smsProvider = "";
        }
        if (emailProvider == null) {
            emailProvider = "";
        }
        if (pollIntervalMs <= 0) {
            pollIntervalMs = 15_000L;
        }
    }

    public boolean canDispatch() {
        return enabled && apiKey != null && !apiKey.isBlank();
    }
}
