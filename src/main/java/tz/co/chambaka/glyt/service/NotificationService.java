package tz.co.chambaka.glyt.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tz.co.chambaka.glyt.config.NotificationServiceProperties;
import tz.co.chambaka.glyt.domain.NotificationOutbox;
import tz.co.chambaka.glyt.repo.NotificationOutboxRepository;

import java.time.Instant;
import java.util.List;

@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final NotificationOutboxRepository outbox;
    private final SmsGatewayClient gateway;
    private final EmailMessageComposer emailComposer;
    private final NotificationServiceProperties properties;

    public NotificationService(
            NotificationOutboxRepository outbox,
            SmsGatewayClient gateway,
            EmailMessageComposer emailComposer,
            NotificationServiceProperties properties
    ) {
        this.outbox = outbox;
        this.gateway = gateway;
        this.emailComposer = emailComposer;
        this.properties = properties;
    }

    @Transactional
    public void enqueue(String channel, String recipient, String templateCode, String payloadJson) {
        if (recipient == null || recipient.isBlank()) {
            return;
        }
        NotificationOutbox row = new NotificationOutbox();
        row.setChannel(channel == null || channel.isBlank() ? "EMAIL" : channel.trim().toUpperCase());
        row.setRecipient(recipient.trim());
        row.setTemplateCode(templateCode);
        row.setPayloadJson(payloadJson);
        row.setStatus("PENDING");
        outbox.save(row);
        log.info("Queued {} notification {} -> {}", row.getChannel(), row.getTemplateCode(), row.getRecipient());
    }

    @Transactional
    public int processPending(int limit) {
        List<NotificationOutbox> pending = outbox.findTop50ByStatusOrderByCreatedAtAsc("PENDING");
        int processed = 0;
        for (NotificationOutbox row : pending) {
            if (processed >= limit) {
                break;
            }
            try {
                deliver(row);
                row.setStatus("SENT");
                row.setSentAt(Instant.now());
                row.setAttempts(row.getAttempts() + 1);
                row.setLastError(null);
            } catch (Exception ex) {
                row.setAttempts(row.getAttempts() + 1);
                row.setLastError(ex.getMessage());
                row.setStatus(row.getAttempts() >= 5 ? "FAILED" : "PENDING");
                log.warn("Notification delivery attempt failed id={} channel={} template={} attempts={}: {}",
                        row.getId(), row.getChannel(), row.getTemplateCode(), row.getAttempts(), ex.getMessage());
            }
            processed++;
        }
        return processed;
    }

    private void deliver(NotificationOutbox row) {
        String channel = row.getChannel() == null ? "EMAIL" : row.getChannel().trim().toUpperCase();
        if ("SMS".equals(channel)) {
            deliverSms(row);
            return;
        }
        deliverEmail(row);
    }

    private void deliverEmail(NotificationOutbox row) {
        EmailMessageComposer.ComposedEmail message = emailComposer.compose(row.getTemplateCode(), row.getPayloadJson());
        String idempotency = idempotencyKey(row);
        if (!properties.canDispatch()) {
            log.info("Deliver EMAIL [{}] to {} (gateway off; logged only) subject={} payload={}",
                    row.getTemplateCode(), row.getRecipient(), message.subject(), row.getPayloadJson());
            return;
        }
        boolean ok = gateway.queueEmail(
                row.getRecipient(),
                message.subject(),
                message.body(),
                message.tag(),
                idempotency
        );
        if (!ok) {
            throw new IllegalStateException("EMAIL queue to notification-service failed for " + row.getRecipient());
        }
    }

    private void deliverSms(NotificationOutbox row) {
        EmailMessageComposer.ComposedEmail message = emailComposer.compose(row.getTemplateCode(), row.getPayloadJson());
        String body = StringUtils.hasText(message.body()) ? message.body() : row.getTemplateCode();
        String idempotency = idempotencyKey(row);
        if (!properties.canDispatch()) {
            log.info("Deliver SMS [{}] to {} (gateway off; logged only) payload={}",
                    row.getTemplateCode(), row.getRecipient(), row.getPayloadJson());
            return;
        }
        boolean ok = gateway.queueSms(
                row.getRecipient(),
                body,
                message.subject(),
                message.tag(),
                idempotency
        );
        if (!ok) {
            throw new IllegalStateException("SMS queue to notification-service failed for " + row.getRecipient());
        }
    }

    private static String idempotencyKey(NotificationOutbox row) {
        String base = (row.getTemplateCode() == null ? "T" : row.getTemplateCode())
                + "-" + (row.getId() == null ? "0" : row.getId())
                + "-" + row.getAttempts();
        return base.length() <= 100 ? base : base.substring(0, 100);
    }
}
