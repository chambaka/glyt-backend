package tz.co.chambaka.glyt.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import tz.co.chambaka.glyt.service.NotificationService;

@Configuration
@EnableScheduling
public class NotificationSchedulingConfig {

    private final NotificationService notifications;
    private final NotificationServiceProperties properties;

    public NotificationSchedulingConfig(
            NotificationService notifications,
            NotificationServiceProperties properties
    ) {
        this.notifications = notifications;
        this.properties = properties;
    }

    @Scheduled(fixedDelayString = "${app.notification.poll-interval-ms:15000}")
    public void drainOutbox() {
        if (!properties.enabled()) {
            return;
        }
        notifications.processPending(50);
    }
}
