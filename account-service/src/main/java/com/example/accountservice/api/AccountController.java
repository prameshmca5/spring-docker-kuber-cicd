package com.example.accountservice.api;

import com.example.accountservice.application.AccountService;
import com.example.accountservice.application.TransferService;
import com.example.accountservice.domain.Account;
import com.example.accountservice.domain.AccountType;
import com.example.platform.idempotency.Idempotency;
import com.example.platform.security.Caller;
import com.example.platform.web.BankingException;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Customer API (through the gateway). Every endpoint acts for the Caller
 * only. POSTs accept an Idempotency-Key header: a retried request with the
 * same key returns the first response instead of running again.
 */
@RestController
@RequestMapping("/api/v1/accounts")
public class AccountController {
    private final AccountService accounts;
    private final TransferService transfers;
    private final Idempotency idempotency;

    public AccountController(AccountService accounts, TransferService transfers, Idempotency idempotency) {
        this.accounts = accounts;
        this.transfers = transfers;
        this.idempotency = idempotency;
    }

    /** The caller's accounts. ?customerId= is accepted only when it is the caller. */
    @GetMapping
    public List<Account> list(Caller caller, @RequestParam(required = false) Long customerId) {
        if (customerId != null && !caller.is(customerId)) {
            throw new BankingException.Forbidden("You can only see your own accounts");
        }
        return accounts.list(caller);
    }

    @GetMapping("/{id}")
    public Account get(Caller caller, @PathVariable Long id) {
        return accounts.get(id, caller);
    }

    @PostMapping
    public ResponseEntity<?> open(Caller caller, @RequestHeader(value = Idempotency.HEADER, required = false) String key,
                                  @Valid @RequestBody OpenAccountRequest request) {
        return idempotency.execute("open:" + caller.id(), key, request, () -> ResponseEntity.status(HttpStatus.CREATED)
                .body(accounts.open(caller, AccountType.valueOf(request.accountType()), request.initialDeposit())));
    }

    /** From one of the caller's accounts; returns that account with its new balance. Blocked: 422 with reasons. */
    @PostMapping("/transfer")
    public ResponseEntity<?> transfer(Caller caller, @RequestHeader(value = Idempotency.HEADER, required = false) String key,
                                      @Valid @RequestBody TransferRequest request) {
        return idempotency.execute("transfer:" + caller.id(), key, request, () -> ResponseEntity.ok(
                transfers.transfer(caller, request.fromAccountId(), request.toAccountNumber(), request.amount(), request.description()).from()));
    }

    /** The caller's money movements, newest first: transfers (completed and blocked), deposits, bill payments. */
    @GetMapping("/transfers")
    public List<MovementView> history(Caller caller, @RequestParam(defaultValue = "50") int limit) {
        return accounts.history(caller, limit).stream().map(MovementView::of).toList();
    }
}
