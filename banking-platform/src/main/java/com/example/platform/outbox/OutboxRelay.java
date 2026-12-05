package com.example.platform.outbox;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

/**
 * Sends unsent outbox events in creation order. Stops a batch at the first
 * failure (keeps the order; retried next run). Logs each event under the
 * trace of the request that created it, so ELK shows the hand-off.
 * One replica per service: with more, add row locking (SKIP LOCKED).
 */
public class OutboxRelay {
    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);
    private final OutboxRepository repository;
    private final OutboxSender sender;

    public OutboxRelay(OutboxRepository repository, OutboxSender sender) {
        this.repository = repository;
        this.sender = sender;
    }

    @Scheduled(fixedDelayString = "${platform.outbox.relay-interval-ms:500}")
    @Transactional
    public int relay() {
        int sent = 0;
        for (OutboxEvent event : repository.findTop100BySentAtIsNullOrderByIdAsc()) {
            String traceId = traceIdOf(event.getTraceparent());
            if (traceId != null) {
                MDC.put("traceId", traceId);
            }
            try {
                sender.send(event);
                event.markSent(Instant.now());
                sent++;
                log.info("Outbox event {} sent to {}", event.getId(), event.getTopic());
            } catch (Exception e) {
                event.markFailed(e.getMessage());
                log.warn("Outbox event {} to {} not sent (attempt {}): {}", event.getId(), event.getTopic(), event.getAttempts(), e.getMessage());
                break;
            } finally {
                MDC.remove("traceId");
            }
        }
        return sent;
    }

    /** Sent events are kept a week for troubleshooting. */
    @Scheduled(fixedDelayString = "PT1H", initialDelayString = "PT5M")
    public int purge() {
        return repository.deleteSentBefore(Instant.now().minus(Duration.ofDays(7)));
    }

    static String traceIdOf(String traceparent) {
        if (traceparent == null) {
            return null;
        }
        String[] parts = traceparent.split("-");
        return parts.length >= 2 ? parts[1] : null;
    }
}
