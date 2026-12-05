package com.example.platform.event;

import java.math.BigDecimal;

/** Payloads for payment-service domain events. */
public final class PaymentEvents {

    public record PaymentScheduled(
            Long paymentId, Long accountId, Long customerId,
            String billerId, String billerName, BigDecimal amount, String dueDate) {}

    public record PaymentDebited(
            Long paymentId, Long accountId, BigDecimal amount) {}

    public record PaymentSettled(
            Long paymentId, Long accountId, BigDecimal amount, String billerName) {}

    public record PaymentFailed(
            Long paymentId, Long accountId, BigDecimal amount, String reason) {}

    public record PaymentRefunded(
            Long paymentId, Long accountId, BigDecimal amount, String reason) {}

    private PaymentEvents() {}
}
