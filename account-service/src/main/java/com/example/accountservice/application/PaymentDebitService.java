package com.example.accountservice.application;

import com.example.accountservice.domain.Movement;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

/** Debits for scheduled bill payments (called by payment-service, inside the cluster only). */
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
}
