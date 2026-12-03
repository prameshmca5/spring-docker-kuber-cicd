package com.example.accountservice.infrastructure.messaging;

import com.example.accountservice.domain.LedgerPosting;
import com.example.platform.event.AccountEvents;
import com.example.platform.event.BankingEventTypes;
import com.example.platform.event.DomainEvent;
import com.example.platform.outbox.Outbox;
import org.springframework.stereotype.Component;

/**
 * Everything account-service tells other services — always through the
 * transactional outbox (stored with the change, sent after commit).
 * Payloads are wrapped in a {@link DomainEvent} envelope so consumers get
 * eventId, eventType and occurredAt without depending on the payload schema.
 */
@Component
public class Events {
    public static final String LEDGER             = "ledger.postings";
    public static final String ACCOUNT_CREATED    = "account.created";
    public static final String TRANSACTION_CREATED = "transaction.created";

    private final Outbox outbox;

    public Events(Outbox outbox) { this.outbox = outbox; }

    public void postToLedger(LedgerPosting posting) {
        outbox.publish(LEDGER, posting.journalId(), posting);
    }

    public void accountOpened(Long accountId, String accountNumber, String type, Long customerId) {
        DomainEvent<AccountEvents.AccountOpened> event = DomainEvent.of(
                BankingEventTypes.ACCOUNT_OPENED,
                new AccountEvents.AccountOpened(accountId, accountNumber, type, customerId));
        outbox.publish(ACCOUNT_CREATED, String.valueOf(customerId), event);
    }

    public void transferCompleted(String reference, Long fromId, Long toId, java.math.BigDecimal amount, String desc) {
        DomainEvent<com.example.platform.event.AccountEvents.TransferCompleted> event = DomainEvent.of(
                BankingEventTypes.TRANSFER_COMPLETED,
                new AccountEvents.TransferCompleted(reference, fromId, toId, amount, desc));
        outbox.publish(TRANSACTION_CREATED, reference, event);
    }

    public void notify(String topic, Long customerId, String type, String message) {
        outbox.publish(topic, String.valueOf(customerId), new NotificationEvent(customerId, type, message));
    }
}
