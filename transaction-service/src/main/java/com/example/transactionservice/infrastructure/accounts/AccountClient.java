package com.example.transactionservice.infrastructure.accounts;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;

import java.math.BigDecimal;
import java.util.List;

/** account-service via Eureka, behind a circuit breaker (banking-platform defaults). */
@FeignClient(name = "account-service")
public interface AccountClient {

    record AccountRef(Long id, String accountNumber) {
    }

    record Balance(Long id, String accountNumber, Long customerId, BigDecimal balance) {
    }

    /** The caller's accounts (account-service checks ownership by X-User-Id). */
    @GetMapping("/api/v1/accounts")
    List<AccountRef> accountsOf(@RequestHeader("X-User-Id") Long userId);

    /** Every account's balance (internal endpoint, not reachable through the gateway). */
    @GetMapping("/internal/accounts/balances")
    List<Balance> balances();
}
