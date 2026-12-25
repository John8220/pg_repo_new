package com.pgmanagement.common.outbox;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Publishes PENDING outbox rows to Kafka, oldest first.
 *
 * Delivery is at-least-once: a row is marked SENT only after the broker acknowledges it. If the process dies
 * between the acknowledgement and the save, the row is sent again. Consumers must deduplicate (InboxProcessor).
 *
 * Ordering: the batch stops at the first row that fails and is retried on the next run, so later events for the
 * same aggregate cannot overtake it. A row that has failed maxAttempts times is marked FAILED and skipped, so one
 * poison message cannot block the rest of the outbox.
 *
 * Several replicas of a service each run this relay, so a row can be sent more than once. That is accepted.
 */
@Component
@ConditionalOnProperty(name = "pg.outbox.relay.enabled", havingValue = "true", matchIfMissing = true)
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);
    static final int BATCH_SIZE = 100;

    private final OutboxRepository outbox;
    private final KafkaTemplate<String, String> kafka;
    private final int maxAttempts;
    private final long sendTimeoutMs;

    public OutboxRelay(OutboxRepository outbox,
                       KafkaTemplate<String, String> kafka,
                       @Value("${pg.outbox.relay.max-attempts:10}") int maxAttempts,
                       @Value("${pg.outbox.relay.send-timeout-ms:10000}") long sendTimeoutMs) {
        this.outbox = outbox;
        this.kafka = kafka;
        this.maxAttempts = maxAttempts;
        this.sendTimeoutMs = sendTimeoutMs;
    }

    @Scheduled(fixedDelayString = "${pg.outbox.relay.interval-ms:1000}")
    public void publishPending() {
        publishBatch();
    }

    /** Publishes one batch. Returns how many rows were acknowledged by the broker. */
    public int publishBatch() {
        List<OutboxMessage> batch = outbox.findTop100ByStatusOrderByCreatedAtAsc(OutboxStatus.PENDING);
        int sent = 0;
        for (OutboxMessage message : batch) {
            try {
                kafka.send(message.getTopic(), message.getMessageKey(), message.getPayload())
                        .get(sendTimeoutMs, TimeUnit.MILLISECONDS);
                message.markSent(Instant.now());
                outbox.save(message);
                sent++;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return sent;
            } catch (Exception e) {
                message.recordFailedAttempt(maxAttempts);
                outbox.save(message);
                log.warn("Could not publish outbox message {} to {} (attempt {} of {}): {}",
                        message.getId(), message.getTopic(), message.getAttempts(), maxAttempts, e.toString());
                if (message.getStatus() == OutboxStatus.PENDING) {
                    // Still retryable: stop here so later messages for the same key do not overtake it.
                    break;
                }
                log.error("Outbox message {} marked FAILED after {} attempts; it needs investigation",
                        message.getId(), maxAttempts);
            }
        }
        return sent;
    }
}
