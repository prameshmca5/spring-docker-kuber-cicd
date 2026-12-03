package com.example.paymentservice.application;

import com.example.paymentservice.domain.Payment;
import com.example.paymentservice.domain.SagaStep;
import com.example.paymentservice.infrastructure.persistence.SagaStepRepository;
import com.example.paymentservice.infrastructure.accounts.AccountClient;
import com.example.paymentservice.infrastructure.messaging.Events;
import com.example.paymentservice.infrastructure.persistence.PaymentRepository;
import com.example.platform.metrics.BankingMetrics;
import com.example.platform.security.Caller;
import com.example.platform.web.BankingException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/** The caller's bill payments: schedule, list, cancel, saga log. Paying is PaymentSaga's job. */
@Service
public class PaymentService {
    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);
    private final PaymentRepository payments;
    private final SagaStepRepository steps;
    private final AccountClient accounts;
    private final Events events;
    private final BankingMetrics metrics;

    public PaymentService(PaymentRepository payments, SagaStepRepository steps,
                          AccountClient accounts, Events events, BankingMetrics metrics) {
        this.payments = payments;
        this.steps    = steps;
        this.accounts = accounts;
        this.metrics  = metrics;
        this.events = events;
    }

    /** The saga log of one of the caller's payments, oldest first. */
    public List<SagaStep> steps(Caller caller, Long id) {
        return steps.findByPaymentIdOrderByIdAsc(get(caller, id).getId());
    }

    private Set<Long> owned(Caller caller) {
        return accounts.accountsOf(caller.id()).stream().map(AccountClient.AccountRef::id).collect(Collectors.toSet());
    }

    public List<Payment> list(Caller caller) {
        Set<Long> owned = owned(caller);
        return payments.mine(caller.id(), owned.isEmpty() ? Set.of(-1L) : owned);
    }

    public Payment get(Caller caller, Long id) {
        return payments.findById(id).filter(p -> caller.is(p.getCustomerId())
                        || (p.getCustomerId() == null && owned(caller).contains(p.getAccountId())))
                .orElseThrow(() -> new BankingException.NotFound("Payment " + id + " not found"));
    }

    @Transactional
    public Payment schedule(Caller caller, Long accountId, String billerId, String billerName, BigDecimal amount, LocalDate dueDate) {
        if (!owned(caller).contains(accountId)) {
            throw new BankingException.NotFound("Account " + accountId + " not found");
        }
        LocalDate due = dueDate == null ? LocalDate.now() : dueDate;
        if (due.isBefore(LocalDate.now())) {
            throw new BankingException.RuleViolation("The due date is in the past", List.of());
        }
        Payment p = payments.save(new Payment(caller.id(), accountId, billerId, billerName, amount, due));
        events.notify(caller.id(), "PAYMENT_SCHEDULED",
                String.format(Locale.ROOT, "%s payment of %.2f scheduled for %s", p.label(), amount, due));
        metrics.paymentScheduled().increment();
        log.info("Scheduled payment {} of {} to {} for {}", p.getId(), amount, p.label(), due);
        return p;
    }

    @Transactional
    public Payment cancel(Caller caller, Long id) {
        Payment p = get(caller, id);
        p.cancel();
        events.notify(caller.id(), "PAYMENT_CANCELLED", String.format(Locale.ROOT, "%s payment of %.2f cancelled", p.label(), p.getAmount()));
        return payments.save(p);
    }
}
