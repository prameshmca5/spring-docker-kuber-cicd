package com.example.paymentservice.infrastructure.accounts;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;

/** account-service via Eureka, behind a circuit breaker (banking-platform defaults). */
@FeignClient(name = "account-service")
public interface AccountClient {

    record AccountRef(Long id, String accountNumber) {
    }

    record Balance(Long id, String accountNumber, Long customerId, BigDecimal balance) {
    }

    record DebitRequest(String reference, Long customerId, BigDecimal amount, String description) {
    }

    record DebitResult(String reference, String status, BigDecimal amount) {
    }

    @GetMapping("/api/v1/accounts")
    List<AccountRef> accountsOf(@RequestHeader("X-User-Id") Long userId);

    /** Internal, idempotent by reference; 422 when the balance is too low. */
    @PostMapping("/internal/accounts/{id}/debit")
    DebitResult debit(@PathVariable("id") Long accountId, @RequestBody DebitRequest request);

    record RefundRequest(String reference, String originalReference, Long customerId, BigDecimal amount, String description) {
    }

    /** Internal saga compensation, idempotent by reference. */
    @PostMapping("/internal/accounts/{id}/refund")
    DebitResult refund(@PathVariable("id") Long accountId, @RequestBody RefundRequest request);

    @GetMapping("/internal/accounts/balances")
    List<Balance> balances();
}
