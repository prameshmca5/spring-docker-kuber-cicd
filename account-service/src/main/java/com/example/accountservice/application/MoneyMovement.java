package com.example.accountservice.application;

import com.example.accountservice.domain.Account;
import com.example.accountservice.domain.LedgerPosting;
import com.example.accountservice.domain.Movement;
import com.example.accountservice.domain.TransferRules;
import com.example.accountservice.infrastructure.messaging.Events;
import com.example.accountservice.infrastructure.persistence.AccountRepository;
import com.example.accountservice.infrastructure.persistence.MovementRepository;
import com.example.platform.web.BankingException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * One money movement in one database transaction: balances, the movement
 * record, the ledger posting and notifications all commit together (the
 * last two via the outbox). Called by {@link TransferService} and
 * {@link PaymentDebitService}, which retry on optimistic-lock conflicts.
 */
@Component
public class MoneyMovement {
    private static final Logger log = LoggerFactory.getLogger(MoneyMovement.class);
    private final AccountRepository accounts;
    private final MovementRepository movements;
    private final Events events;

    public MoneyMovement(AccountRepository accounts, MovementRepository movements, Events events) {
        this.accounts = accounts;
        this.movements = movements;
        this.events = events;
    }

    /** Result of a transfer attempt: completed, or blocked with reasons (both are committed). */
    public record Outcome(Movement movement, Account from) {
        public boolean blocked() { return movement.getStatus() == Movement.Status.BLOCKED; }
    }

    @Transactional
    public Outcome transfer(Long customerId, Long fromAccountId, String toNumber, BigDecimal amount, String description) {
        Account from = accounts.findById(fromAccountId).filter(a -> a.isOwnedBy(customerId))
                .orElseThrow(() -> new BankingException.NotFound("Account " + fromAccountId + " not found"));
        Account to = accounts.findByAccountNumber(toNumber)
                .orElseThrow(() -> new BankingException.NotFound("No account with number " + toNumber));
        if (from.getId().equals(to.getId())) {
            throw new BankingException.RuleViolation("Choose a different account to transfer to", List.of());
        }
        LocalDateTime now = LocalDateTime.now();
        List<BigDecimal> recent = movements.recentAmounts(from.getId(), PageRequest.of(0, 30));
        BigDecimal average = recent.isEmpty() ? null
                : recent.stream().reduce(BigDecimal.ZERO, BigDecimal::add).divide(BigDecimal.valueOf(recent.size()), 2, RoundingMode.HALF_UP);
        List<String> reasons = TransferRules.evaluate(new TransferRules.Facts(from.type(), amount,
                movements.sentSince(from.getId(), LocalDate.now().atStartOfDay()),
                !movements.hasPaid(customerId, to.getId()),
                movements.countToPayeeSince(from.getId(), to.getId(), now.minusMinutes(TransferRules.RAPID_REPEAT_MINUTES)),
                average, recent.size()));
        String note = description == null || description.isBlank() ? null : description.trim();
        String reference = "TRF-" + UUID.randomUUID();

        if (!reasons.isEmpty()) {
            Movement blocked = movements.save(new Movement(reference, Movement.Kind.TRANSFER, Movement.Status.BLOCKED, customerId,
                    from, to, null, amount, note, reasons));
            events.notify(Events.TRANSACTION_CREATED, customerId, "TRANSFER_BLOCKED",
                    String.format(Locale.ROOT, "Transfer of %.2f to %s was blocked: %s", amount, to.getAccountNumber(), String.join("; ", reasons)));
            log.warn("Transfer {} from {} to {} blocked: {}", reference, from.getAccountNumber(), to.getAccountNumber(), reasons);
            return new Outcome(blocked, from);
        }

        from.debit(amount);              // throws "Insufficient funds" (nothing saved)
        to.credit(amount);
        accounts.save(from);
        accounts.save(to);
        Movement done = movements.save(new Movement(reference, Movement.Kind.TRANSFER, Movement.Status.COMPLETED, customerId,
                from, to, null, amount, note, List.of()));
        String suffix = note == null ? "" : " - " + note;
        events.postToLedger(LedgerPosting.transfer(reference, from, to, amount, "Transfer " + from.getAccountNumber() + " → "
                + to.getAccountNumber() + suffix));
        events.notify(Events.TRANSACTION_CREATED, customerId, "TRANSFER_SENT",
                String.format(Locale.ROOT, "%.2f sent to %s", amount, to.getAccountNumber()));
        if (!to.isOwnedBy(customerId)) {
            events.notify(Events.TRANSACTION_CREATED, to.getCustomerId(), "TRANSFER_RECEIVED",
                    String.format(Locale.ROOT, "%.2f received from %s", amount, from.getAccountNumber()));
        }
        log.info("Transferred {} from {} to {} ({})", amount, from.getAccountNumber(), to.getAccountNumber(), reference);
        return new Outcome(done, from);
    }

    /**
     * Internal debit for a bill payment, idempotent by reference: a repeat
     * returns the first result without debiting again.
     */
    @Transactional
    public Movement billPayment(Long customerId, Long accountId, String reference, BigDecimal amount, String description) {
        Movement existing = movements.findByReference(reference).orElse(null);
        if (existing != null) {
            return existing;
        }
        Account from = accounts.findById(accountId).filter(a -> a.isOwnedBy(customerId))
                .orElseThrow(() -> new BankingException.NotFound("Account " + accountId + " not found"));
        from.debit(amount);
        accounts.save(from);
        Movement done = movements.save(new Movement(reference, Movement.Kind.BILL_PAYMENT, Movement.Status.COMPLETED, customerId,
                from, null, description, amount, description, List.of()));
        events.postToLedger(LedgerPosting.billPayment(reference, from, amount, description));
        log.info("Bill payment {} of {} debited from {}", reference, amount, from.getAccountNumber());
        return done;
    }

    /**
     * Saga compensation for a bill payment: credits the account back.
     * Idempotent by reference; only against a completed bill payment of the
     * same account and customer, and never more than was debited.
     */
    @Transactional
    public Movement refund(Long customerId, Long accountId, String reference, String originalReference, BigDecimal amount, String description) {
        Movement existing = movements.findByReference(reference).orElse(null);
        if (existing != null) {
            return existing;
        }
        Movement original = movements.findByReference(originalReference)
                .filter(m -> m.getKind() == Movement.Kind.BILL_PAYMENT && m.getStatus() == Movement.Status.COMPLETED)
                .filter(m -> accountId.equals(m.getFromAccountId()) && customerId.equals(m.getCustomerId()))
                .orElseThrow(() -> new BankingException.NotFound("No bill payment " + originalReference + " to refund"));
        if (amount.compareTo(original.getAmount()) > 0) {
            throw new BankingException.RuleViolation("Refund exceeds the original payment", List.of("Paid " + original.getAmount()));
        }
        Account account = accounts.findById(accountId).orElseThrow(() -> new BankingException.NotFound("Account " + accountId + " not found"));
        account.credit(amount);
        accounts.save(account);
        Movement done = movements.save(new Movement(reference, Movement.Kind.REFUND, Movement.Status.COMPLETED, customerId,
                null, account, null, amount, description, List.of()));
        events.postToLedger(LedgerPosting.refund(reference, account, amount, description));
        log.info("Refund {} of {} credited to {} (compensates {})", reference, amount, account.getAccountNumber(), originalReference);
        return done;
    }
}
