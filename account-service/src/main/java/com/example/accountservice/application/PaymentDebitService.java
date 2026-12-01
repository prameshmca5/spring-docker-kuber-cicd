package com.example.accountservice.application;

import com.example.accountservice.domain.Movement;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

/** Debits (and saga compensations) for scheduled bill payments (called by payment-service, inside the cluster only). */
@Service
public class PaymentDebitService {
    private final MoneyMovement money;

    public PaymentDebitService(MoneyMovement money) {
        this.money = money;
    }

    public Movement debit(Long customerId, Long accountId, String reference, BigDecimal amount, String description) {
        return Retry.onConflict("bill payment " + reference,
                () -> money.billPayment(customerId, accountId, reference, amount, description));
    }

    /** Compensation step of the bill-payment saga. */
    public Movement refund(Long customerId, Long accountId, String reference, String originalReference, BigDecimal amount, String description) {
        return Retry.onConflict("refund " + reference,
                () -> money.refund(customerId, accountId, reference, originalReference, amount, description));
    }
}
