package com.example.transactionservice;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** Body of POST /api/v1/transactions (sent by account-service for transfers). */
public record TransactionRequest(
        @NotNull(message = "accountId is required") Long accountId,
        @NotNull(message = "amount is required") @Positive(message = "amount must be greater than 0") Double amount,
        @NotBlank(message = "type is required") @Pattern(regexp = "CREDIT|DEBIT", message = "type must be CREDIT or DEBIT") String type,
        @Size(max = 200, message = "description must be at most 200 characters") String description) {

    BankTransaction toEntity() {
        BankTransaction t = new BankTransaction();
        t.setAccountId(accountId);
        t.setAmount(amount);
        t.setType(type);
        t.setDescription(description);
        return t;
    }
}
