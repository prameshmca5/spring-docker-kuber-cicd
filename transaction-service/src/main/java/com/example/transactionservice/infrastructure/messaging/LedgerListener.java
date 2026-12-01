package com.example.transactionservice.infrastructure.messaging;

import com.example.transactionservice.application.LedgerService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Posts journals from account-service. Runs in the trace of the request that
 * moved the money (the outbox keeps its traceparent). An invalid journal is
 * logged as ERROR (an alert in ELK) and skipped, so it can't block the topic.
 */
@Component
public class LedgerListener {
    private static final Logger log = LoggerFactory.getLogger(LedgerListener.class);
    private final LedgerService ledger;

    public LedgerListener(LedgerService ledger) {
        this.ledger = ledger;
    }

    @KafkaListener(topics = "ledger.postings", groupId = "ledger")
    public void onPosting(PostingMessage message) {
        try {
            ledger.post(message);
        } catch (IllegalArgumentException invalid) {
            log.error("Rejected ledger posting {}: {}", message.journalId(), invalid.getMessage());
        }
    }
}
