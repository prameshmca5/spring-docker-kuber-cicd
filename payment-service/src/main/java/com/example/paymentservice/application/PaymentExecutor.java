package com.example.paymentservice.application;

import com.example.paymentservice.domain.Payment;
import com.example.paymentservice.infrastructure.accounts.AccountClient;
import com.example.paymentservice.infrastructure.messaging.Events;
import com.example.paymentservice.infrastructure.persistence.PaymentRepository;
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
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Pays due payments: debits the account through account-service (reference
 * payment-<id>, so a retry never debits twice), then marks the payment PAID,
 * or FAILED with the reason (insufficient funds, closed account). If
 * account-service is unavailable the payment stays SCHEDULED and is retried
 * on the next run. Each payment commits on its own, with its notification.
 */
@Component
public class PaymentExecutor {
    private static final Logger log = LoggerFactory.getLogger(PaymentExecutor.class);
    private static final Pattern MESSAGE = Pattern.compile("\"message\"\\s*:\\s*\"([^\"]*)\"");
    private final PaymentRepository payments;
    private final AccountClient accounts;
    private final Events events;
    private final TransactionTemplate tx;
    private final Clock clock;

    public PaymentExecutor(PaymentRepository payments, AccountClient accounts, Events events, PlatformTransactionManager tm, Clock clock) {
        this.payments = payments;
        this.accounts = accounts;
        this.events = events;
        this.tx = new TransactionTemplate(tm);
        this.clock = clock;
    }

    /** Summary of one run. */
    public record Run(int paid, int failed, int retryLater) {
    }

    @Scheduled(initialDelayString = "PT20S", fixedDelayString = "${payments.executor.interval:PT30S}")
    public Run executeDue() {
        var due = payments.due(LocalDate.now(clock), PageRequest.of(0, 50));
        if (due.isEmpty()) {
            return new Run(0, 0, 0);
        }
        Map<Long, Long> owners = due.stream().anyMatch(p -> p.getCustomerId() == null)
                ? accounts.balances().stream().collect(Collectors.toMap(AccountClient.Balance::id, AccountClient.Balance::customerId, (a, b) -> a))
                : Map.of();
        int paid = 0, failed = 0, later = 0;
        for (Payment p : due) {
            p.assignCustomer(owners.get(p.getAccountId()));
            String outcome = execute(p);
            switch (outcome) {
                case Payment.PAID -> paid++;
                case Payment.FAILED -> failed++;
                default -> later++;
            }
        }
        log.info("Payment run: {} paid, {} failed, {} to retry", paid, failed, later);
        return new Run(paid, failed, later);
    }

    String execute(Payment p) {
        String reason;
        try {
            if (p.getCustomerId() == null) {
                reason = "Account " + p.getAccountId() + " not found";
            } else {
                accounts.debit(p.getAccountId(), new AccountClient.DebitRequest("payment-" + p.getId(), p.getCustomerId(), p.getAmount(),
                        "Bill payment: " + p.label()));
                reason = null;
            }
        } catch (RuntimeException e) {
            FeignException feign = feignCause(e);
            if (feign == null || feign.status() >= 500 || feign.status() < 400) {
                log.warn("Payment {} not attempted (account-service unavailable: {}); retried next run", p.getId(), e.toString());
                return Payment.SCHEDULED;
            }
            reason = messageOf(feign);
        }
        String why = reason;
        tx.executeWithoutResult(s -> {
            Payment fresh = payments.findById(p.getId()).orElseThrow();
            fresh.assignCustomer(p.getCustomerId());
            if (why == null) {
                fresh.markPaid(LocalDateTime.now(clock));
                events.notify(fresh.getCustomerId(), "PAYMENT_PAID",
                        String.format(Locale.ROOT, "%s payment of %.2f paid", fresh.label(), fresh.getAmount()));
            } else {
                fresh.markFailed(why);
                if (fresh.getCustomerId() != null) {
                    events.notify(fresh.getCustomerId(), "PAYMENT_FAILED",
                            String.format(Locale.ROOT, "%s payment of %.2f failed: %s", fresh.label(), fresh.getAmount(), why));
                }
            }
            payments.save(fresh);
        });
        if (why == null) {
            log.info("Payment {} of {} to {} paid", p.getId(), p.getAmount(), p.label());
            return Payment.PAID;
        }
        log.warn("Payment {} of {} to {} failed: {}", p.getId(), p.getAmount(), p.label(), why);
        return Payment.FAILED;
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
        Matcher m = MESSAGE.matcher(f.contentUTF8());
        return m.find() ? m.group(1) : "Declined by the bank (HTTP " + f.status() + ")";
    }
}
