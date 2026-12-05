package com.example.platform.metrics;

import io.micrometer.core.instrument.*;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

/**
 * Pre-wired Micrometer metrics for the banking domain.
 * Any service that imports banking-platform gets these automatically.
 * Usage:  metrics.transfer().record(duration, TimeUnit.MILLISECONDS);
 *         metrics.paymentSettled().increment();
 */
@Component
public class BankingMetrics {

    private final Timer    transferTimer;
    private final Counter  transfersCompleted;
    private final Counter  transfersBlocked;
    private final Counter  paymentsScheduled;
    private final Counter  paymentsSettled;
    private final Counter  paymentsRefunded;
    private final Counter  paymentsFailed;
    private final Counter  accountsOpened;
    private final Counter  loginAttempts;
    private final Counter  loginFailures;
    private final Counter  apiErrors;

    public BankingMetrics(MeterRegistry registry) {
        transferTimer      = Timer.builder("banking.transfer.duration")
                .description("End-to-end time of a money transfer").register(registry);
        transfersCompleted = counter(registry, "banking.transfers",   "outcome", "completed");
        transfersBlocked   = counter(registry, "banking.transfers",   "outcome", "blocked");
        paymentsScheduled  = counter(registry, "banking.payments",    "outcome", "scheduled");
        paymentsSettled    = counter(registry, "banking.payments",    "outcome", "settled");
        paymentsRefunded   = counter(registry, "banking.payments",    "outcome", "refunded");
        paymentsFailed     = counter(registry, "banking.payments",    "outcome", "failed");
        accountsOpened     = counter(registry, "banking.accounts",    "event",   "opened");
        loginAttempts      = counter(registry, "banking.auth.login",  "outcome", "attempt");
        loginFailures      = counter(registry, "banking.auth.login",  "outcome", "failure");
        apiErrors          = counter(registry, "banking.api.errors",  "type",    "unhandled");
    }

    private static Counter counter(MeterRegistry r, String name, String tagKey, String tagVal) {
        return Counter.builder(name).tag(tagKey, tagVal).register(r);
    }

    public Timer    transfer()          { return transferTimer; }
    public Counter  transferCompleted() { return transfersCompleted; }
    public Counter  transferBlocked()   { return transfersBlocked; }
    public Counter  paymentScheduled()  { return paymentsScheduled; }
    public Counter  paymentSettled()    { return paymentsSettled; }
    public Counter  paymentRefunded()   { return paymentsRefunded; }
    public Counter  paymentFailed()     { return paymentsFailed; }
    public Counter  accountOpened()     { return accountsOpened; }
    public Counter  loginAttempt()      { return loginAttempts; }
    public Counter  loginFailure()      { return loginFailures; }
    public Counter  apiError()          { return apiErrors; }

    /** Convenience: record transfer duration with auto-stop. */
    public Timer.Sample startTransferSample() { return Timer.start(); }
    public void stopTransferSample(Timer.Sample s) { s.stop(transferTimer); }
}
