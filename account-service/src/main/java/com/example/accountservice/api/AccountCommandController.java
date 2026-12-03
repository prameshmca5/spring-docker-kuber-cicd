package com.example.accountservice.api;

import com.example.accountservice.application.command.AccountCommandService;
import com.example.accountservice.application.query.AccountSummary;
import com.example.accountservice.domain.AccountType;
import com.example.platform.idempotency.Idempotency;
import com.example.platform.security.Caller;
import com.example.platform.web.ApiVersion;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Command side — state-changing POST endpoints.
 * All writes accept an Idempotency-Key so retries are safe.
 */
@RestController
@RequestMapping("/api/v1/accounts")
@ApiVersion("v1")
public class AccountCommandController {

    private final AccountCommandService commands;
    private final Idempotency           idempotency;

    public AccountCommandController(AccountCommandService commands, Idempotency idempotency) {
        this.commands     = commands;
        this.idempotency  = idempotency;
    }

    @PostMapping
    public ResponseEntity<?> open(Caller caller,
                                  @RequestHeader(value = Idempotency.HEADER, required = false) String key,
                                  @Valid @RequestBody OpenAccountRequest request) {
        return idempotency.execute("open:" + caller.id(), key, request, () ->
                ResponseEntity.status(HttpStatus.CREATED)
                        .body(commands.open(caller, AccountType.valueOf(request.accountType()),
                                request.initialDeposit())));
    }

    @PostMapping("/transfer")
    public ResponseEntity<?> transfer(Caller caller,
                                      @RequestHeader(value = Idempotency.HEADER, required = false) String key,
                                      @Valid @RequestBody TransferRequest request) {
        return idempotency.execute("transfer:" + caller.id(), key, request, () ->
                ResponseEntity.ok(commands.transfer(caller, request.fromAccountId(),
                        request.toAccountNumber(), request.amount(), request.description())));
    }
}
