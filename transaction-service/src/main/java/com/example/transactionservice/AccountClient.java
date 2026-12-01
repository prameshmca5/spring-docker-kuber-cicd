package com.example.transactionservice;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;

import java.util.List;

/** account-service via Eureka: which accounts does this customer own? */
@FeignClient(name = "account-service")
public interface AccountClient {

    record AccountRef(Long id) {
    }

    @GetMapping("/api/v1/accounts")
    List<AccountRef> accountsOf(@RequestHeader(TransactionController.USER) Long userId);
}
