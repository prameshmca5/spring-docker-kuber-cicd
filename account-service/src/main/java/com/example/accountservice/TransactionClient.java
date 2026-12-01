package com.example.accountservice;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

/** transaction-service, found through Eureka (service-to-service, not via the gateway). */
@FeignClient(name = "transaction-service")
public interface TransactionClient {
    @PostMapping("/api/v1/transactions")
    void record(@RequestBody TransactionRecord transaction);
}
