package com.example.paymentservice.application;

import com.example.paymentservice.domain.Payment;
import com.example.paymentservice.domain.SagaStep;
import com.example.paymentservice.domain.SagaStep.Outcome;
import com.example.paymentservice.domain.SagaStep.Step;
import com.example.paymentservice.infrastructure.accounts.AccountClient;
import com.example.paymentservice.infrastructure.billers.BillerGateway;
import com.example.paymentservice.infrastructure.messaging.Events;
import com.example.paymentservice.infrastructure.persistence.PaymentRepository;
import com.example.paymentservice.infrastructure.persistence.SagaStepRepository;
import feign.FeignException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Orchestrated saga for bill payments, spanning account-service and the biller:
 *
 *   1 DEBIT   account-service debits the account (reference payment-<id>)
 *   2 SETTLE  the biller accepts the payment
 *   3 REFUND  compensation when step 2 fails for good (reference refund-payment-<id>)
 *
 * The state is saved after every step (with a saga-log entry and the
 * customer's notification, in one transaction), so a crash or restart resumes
 * where it stopped. Every remote step is idempotent, so resuming never
 * debits or refunds twice. Outages (account-service down, biller
 * unreachable) leave the saga where it is and the next run retries; a
 * biller still unreachable after MAX_SETTLE_ATTEMPTS is compensated.
 */
@Component
public class PaymentSaga {
    public static final int MAX_SETTLE_ATTEMPTS = 5;
    private static final Logger log = LoggerFactory.getLogger(PaymentSaga.class);
    private static final Pattern MESSAGE = Pattern.compile("\"message\"\\s*:\\s*\"([^\"]*)\"");
    private final PaymentRepository payments;
    private final SagaStepRepository steps;
    private final AccountClient accounts;
    private final BillerGateway billers;
    private final Events events;
    private final TransactionTemplate tx;
    private final Clock clock;

    public PaymentSaga(PaymentRepository payments, SagaStepRepository steps, AccountClient accounts, BillerGateway billers,
                       Events events, PlatformTransactionManager tm, Clock clock) {
        this.payments = payments;
        this.steps = steps;
        this.accounts = accounts;
        this.billers = billers;
        this.events = events;
        this.tx = new TransactionTemplate(tm);
        this.clock = clock;
    }

    /** Summary of one run: sagas that reached each end state, and those waiting to retry. */
    public record Run(int paid, int failed, int refunded, int waiting) {
    }

    @Scheduled(initialDelayString = "PT20S", fixedDelayString = "${payments.executor.interval:PT30S}")
    public Run run() {
        List<Payment> work = payments.work(LocalDate.now(clock), PageRequest.of(0, 50));
        if (work.isEmpty()) {
            return new Run(0, 0, 0, 0);
        }
        Map<Long, Long> owners = work.stream().anyMatch(p -> p.getCustomerId() == null)
                ? accounts.balances().stream().collect(Collectors.toMap(AccountClient.Balance::id, AccountClient.Balance::customerId, (a, b) -> a))
                : Map.of();
        int paid = 0, failed = 0, refunded = 0, waiting = 0;
        for (Payment p : work) {
            p.assignCustomer(owners.get(p.getAccountId()));
            switch (advance(p)) {
                case Payment.PAID -> paid++;
                case Payment.FAILED -> failed++;
                case Payment.REFUNDED -> refunded++;
                default -> waiting++;
            }
        }
        log.info("Payment saga run: {} paid, {} failed, {} refunded, {} waiting", paid, failed, refunded, waiting);
        return new Run(paid, failed, refunded, waiting);
    }

    /** Runs the saga's next steps until it ends or has to wait; returns the status it stopped at. */
    String advance(Payment p) {
        Payment current = p;
        while (true) {
            String status = current.getStatus();
            Payment next = switch (status) {
                case Payment.SCHEDULED -> debit(current);
                case Payment.DEBITED -> settle(current);
                case Payment.REFUND_PENDING -> refund(current);
                default -> null;
            };
            if (next == null || next.getStatus().equals(status)) {
                return status;            // ended, or waiting for a retry
            }
            current = next;
        }
    }

    private Payment debit(Payment p) {
        if (p.getCustomerId() == null) {
            return commit(p, Step.DEBIT, Outcome.REJECTED, "Account " + p.getAccountId() + " not found",
                    x -> x.markFailed("Account " + p.getAccountId() + " not found"), null);
        }
        try {
            accounts.debit(p.getAccountId(), new AccountClient.DebitRequest(ref(p), p.getCustomerId(), p.getAmount(), "Bill payment: " + p.label()));
        } catch (RuntimeException e) {
            FeignException f = feignCause(e);
            if (isOutage(f)) {
                return retry(p, Step.DEBIT, "account-service unavailable: " + e.getMessage());
            }
            String why = messageOf(f);
            return commit(p, Step.DEBIT, Outcome.REJECTED, why, x -> x.markFailed(why),
                    String.format(Locale.ROOT, "%s payment of %.2f failed: %s", p.label(), p.getAmount(), why));
        }
        return commit(p, Step.DEBIT, Outcome.DONE, "Debited " + p.getAmount() + " (" + ref(p) + ")", Payment::markDebited, null);
    }

    private Payment settle(Payment p) {
        try {
            String confirmation = billers.settle(p.getBillerId(), p.getAmount(), ref(p));
            return commit(p, Step.SETTLE, Outcome.DONE, "Confirmed by biller: " + confirmation,
                    x -> x.markPaid(LocalDateTime.now(clock), confirmation),
                    String.format(Locale.ROOT, "%s payment of %.2f paid", p.label(), p.getAmount()));
        } catch (BillerGateway.Rejected rejected) {
            String why = "Biller rejected the payment: " + rejected.getMessage();
            return commit(p, Step.SETTLE, Outcome.REJECTED, why, x -> x.markRefundPending(why), null);
        } catch (BillerGateway.Unavailable unavailable) {
            int attempts = tx.execute(s -> {
                Payment fresh = payments.findById(p.getId()).orElseThrow();
                int n = fresh.recordUnavailable();
                payments.save(fresh);
                return n;
            });
            if (attempts >= MAX_SETTLE_ATTEMPTS) {
                String why = "Biller unavailable after " + attempts + " attempts";
                return commit(p, Step.SETTLE, Outcome.REJECTED, why, x -> x.markRefundPending(why), null);
            }
            return retry(p, Step.SETTLE, unavailable.getMessage() + " (attempt " + attempts + " of " + MAX_SETTLE_ATTEMPTS + ")");
        }
    }

    private Payment refund(Payment p) {
        try {
            accounts.refund(p.getAccountId(), new AccountClient.RefundRequest("refund-" + ref(p), ref(p), p.getCustomerId(), p.getAmount(),
                    "Refund: " + p.label()));
        } catch (RuntimeException e) {
            FeignException f = feignCause(e);
            if (!isOutage(f)) {
                // A refund account-service refuses needs a person: stays REFUND_PENDING, alert in ELK.
                log.error("Refund of payment {} refused: {}", p.getId(), messageOf(f));
            }
            return retry(p, Step.REFUND, "Refund not done yet: " + e.getMessage());
        }
        return commit(p, Step.REFUND, Outcome.DONE, "Refunded " + p.getAmount() + " (refund-" + ref(p) + ")", Payment::markRefunded,
                String.format(Locale.ROOT, "%s payment of %.2f could not be completed and was refunded: %s",
                        p.label(), p.getAmount(), p.getFailureReason()));
    }

    /** Saves the transition, its saga-log entry and the notification together; returns the saved payment. */
    private Payment commit(Payment p, Step step, Outcome outcome, String detail, Consumer<Payment> transition, String notification) {
        Payment saved = tx.execute(s -> {
            Payment fresh = payments.findById(p.getId()).orElseThrow();
            fresh.assignCustomer(p.getCustomerId());
            transition.accept(fresh);
            steps.save(new SagaStep(fresh.getId(), step, outcome, detail));
            if (notification != null && fresh.getCustomerId() != null) {
                events.notify(fresh.getCustomerId(), "PAYMENT_" + fresh.getStatus(), notification);
            }
            return payments.save(fresh);
        });
        log.info("Payment {} {} {}: {} → {}", p.getId(), step, outcome, detail, saved.getStatus());
        return saved;
    }

    private Payment retry(Payment p, Step step, String detail) {
        tx.executeWithoutResult(s -> steps.save(new SagaStep(p.getId(), step, Outcome.RETRY, detail)));
        log.warn("Payment {} {}: {}; retried next run", p.getId(), step, detail);
        return p;
    }

    private static String ref(Payment p) {
        return "payment-" + p.getId();
    }

    /** No HTTP answer, or a 5xx: the other side is down; anything 4xx is a real answer. */
    static boolean isOutage(FeignException f) {
        return f == null || f.status() >= 500 || f.status() < 400;
    }

    public static FeignException feignCause(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof FeignException f) {
                return f;
            }
            if (t.getCause() == t) {
                break;
            }
        }
        return null;
    }

    public static String messageOf(FeignException f) {
        if (f == null) {
            return "Declined by the bank";
        }
        Matcher m = MESSAGE.matcher(f.contentUTF8());
        return m.find() ? m.group(1) : "Declined by the bank (HTTP " + f.status() + ")";
    }
}
