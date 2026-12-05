package com.example.accountservice.application;

import com.example.platform.security.Caller;
import com.example.platform.web.BankingException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

/** Transfers for the caller: rules, retries on concurrent changes, blocked transfers reported as 422. */
@Service
public class TransferService {
    private final MoneyMovement money;

    public TransferService(MoneyMovement money) {
        this.money = money;
    }

    public MoneyMovement.Outcome transfer(Caller caller, Long fromAccountId, String toNumber, BigDecimal amount, String description) {
        MoneyMovement.Outcome outcome = Retry.onConflict("transfer",
                () -> money.transfer(caller.id(), fromAccountId, toNumber.trim(), amount, description));
        if (outcome.blocked()) {
            // The blocked attempt is already committed (history, notification); now tell the caller why.
            throw new BankingException.RuleViolation("Transfer blocked", outcome.movement().reasonList());
        }
        return outcome;
    }
}
