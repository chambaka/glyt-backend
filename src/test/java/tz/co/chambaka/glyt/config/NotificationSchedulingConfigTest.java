package tz.co.chambaka.glyt.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tz.co.chambaka.glyt.service.NotificationService;

import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class NotificationSchedulingConfigTest {

    @Mock NotificationService notifications;
    @Mock NotificationServiceProperties properties;

    @Test
    void drainOutboxSkippedWhenDisabled() {
        when(properties.enabled()).thenReturn(false);
        new NotificationSchedulingConfig(notifications, properties).drainOutbox();
        verify(notifications, never()).processPending(50);
    }

    @Test
    void drainOutboxProcessesWhenEnabled() {
        when(properties.enabled()).thenReturn(true);
        new NotificationSchedulingConfig(notifications, properties).drainOutbox();
        verify(notifications).processPending(50);
    }
}
