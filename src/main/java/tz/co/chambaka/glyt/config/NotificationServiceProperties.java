package tz.co.chambaka.glyt.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.notification")
public record NotificationServiceProperties(
        boolean enabled,
        String baseUrl,
        String apiKey,
        /** SMS {@code senderName} (source id). Required by notification-service for SMS. */
        String senderName,
        /** From address for EMAIL queues ({@code from}; required by notification-service). */
        String fromEmail,
        /** EMAIL {@code fromName} (display name). Required by notification-service for EMAIL. */
        String fromName,
        /** Calling app id sent as {@code client} (e.g. golyt). */
        String client,
        /** Optional SMS provider id (empty → service sms-default). */
        String smsProvider,
        /** Optional EMAIL provider id (empty → service email-default). */
        String emailProvider,
        /** Per-request SMS credentials forwarded as {@code credentials}. */
        SmsCredentials smsCredentials,
        /** Per-request EMAIL credentials forwarded as {@code credentials}. */
        EmailCredentials emailCredentials,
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
        if (fromEmail == null || fromEmail.isBlank()) {
            fromEmail = "info@golyt.co.tz";
        }
        if (fromName == null || fromName.isBlank()) {
            fromName = "GoLyt";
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
        if (smsCredentials == null) {
            smsCredentials = new SmsCredentials(null, null, null);
        }
        if (emailCredentials == null) {
            emailCredentials = new EmailCredentials(null, null, null, null, null);
        }
        if (pollIntervalMs <= 0) {
            pollIntervalMs = 15_000L;
        }
    }

    public boolean canDispatch() {
        return enabled && apiKey != null && !apiKey.isBlank();
    }

    public record SmsCredentials(String apiKey, String secretKey, String apiUrl) {
        public SmsCredentials {
            if (apiKey == null) {
                apiKey = "";
            }
            if (secretKey == null) {
                secretKey = "";
            }
            if (apiUrl == null) {
                apiUrl = "";
            }
        }
    }

    public record EmailCredentials(
            String username,
            String password,
            String host,
            String port,
            String startTls
    ) {
        public EmailCredentials {
            if (username == null) {
                username = "";
            }
            if (password == null) {
                password = "";
            }
            if (host == null) {
                host = "";
            }
            if (port == null) {
                port = "";
            }
            if (startTls == null) {
                startTls = "";
            }
        }
    }
}
