package com.example.accountservice.infrastructure.messaging;

import com.example.accountservice.domain.LedgerPosting;
import com.example.platform.outbox.Outbox;
import org.springframework.stereotype.Component;

/**
 * Everything account-service tells other services, always through the
 * transactional outbox (stored with the change, sent after commit).
 */
@Component
public class Events {
    public static final String LEDGER = "ledger.postings";
    public static final String ACCOUNT_CREATED = "account.created";
    public static final String TRANSACTION_CREATED = "transaction.created";

    private final Outbox outbox;

    public Events(Outbox outbox) {
        this.outbox = outbox;
    }

    public void postToLedger(LedgerPosting posting) {
        outbox.publish(LEDGER, posting.journalId(), posting);
    }

    public void notify(String topic, Long customerId, String type, String message) {
        outbox.publish(topic, String.valueOf(customerId), new NotificationEvent(customerId, type, message));
    }
}
