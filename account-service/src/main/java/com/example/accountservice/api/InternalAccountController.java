package com.example.accountservice.api;

import com.example.accountservice.application.PaymentDebitService;
import com.example.accountservice.domain.Movement;
import com.example.accountservice.infrastructure.persistence.AccountRepository;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;

/**
 * Service-to-service API, inside the cluster only: the gateway routes
 * /api/v1/accounts/** and never /internal/**.
 */
@RestController
@RequestMapping("/internal/accounts")
public class InternalAccountController {
    private final PaymentDebitService debits;
    private final AccountRepository accounts;

    public InternalAccountController(PaymentDebitService debits, AccountRepository accounts) {
        this.debits = debits;
        this.accounts = accounts;
    }

    public record DebitResult(String reference, String status, BigDecimal amount) {
    }

    public record Balance(Long id, String accountNumber, Long customerId, BigDecimal balance) {
    }

    /** Debit for a scheduled bill payment (payment-service). Insufficient funds: 422. */
    @PostMapping("/{id}/debit")
    public DebitResult debit(@PathVariable Long id, @Valid @RequestBody DebitRequest request) {
        Movement m = debits.debit(request.customerId(), id, request.reference(), request.amount(), request.description());
        return new DebitResult(m.getReference(), m.getStatus().name(), m.getAmount());
    }

    /** Saga compensation: credits back a bill payment the biller rejected (payment-service). */
    @PostMapping("/{id}/refund")
    public DebitResult refund(@PathVariable Long id, @Valid @RequestBody RefundRequest request) {
        Movement m = debits.refund(request.customerId(), id, request.reference(), request.originalReference(), request.amount(),
                request.description());
        return new DebitResult(m.getReference(), m.getStatus().name(), m.getAmount());
    }

    /** Every account's balance, for the ledger's reconciliation (transaction-service). */
    @GetMapping("/balances")
    public List<Balance> balances() {
        return accounts.findAll().stream()
                .map(a -> new Balance(a.getId(), a.getAccountNumber(), a.getCustomerId(), a.getBalance())).toList();
    }
}
