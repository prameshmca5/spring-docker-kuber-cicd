package com.example.accountservice;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Every endpoint acts for the caller only: X-User-Id is set by the gateway
 * from the verified JWT (client copies are stripped there).
 */
@RestController
@RequestMapping("/api/v1/accounts")
public class AccountController {
    static final String USER = "X-User-Id";

    private final AccountService service;

    public AccountController(AccountService service) {
        this.service = service;
    }

    /** The caller's accounts. ?customerId= is accepted only when it is the caller. */
    @GetMapping
    public List<Account> list(@RequestHeader(USER) Long userId, @RequestParam(required = false) Long customerId) {
        if (customerId != null && !customerId.equals(userId)) {
            throw new ForbiddenException("You can only see your own accounts");
        }
        return service.list(userId);
    }

    @GetMapping("/{id}")
    public Account get(@RequestHeader(USER) Long userId, @PathVariable Long id) {
        return service.get(id, userId);
    }

    @PostMapping
    public ResponseEntity<Account> open(@RequestHeader(USER) Long userId, @Valid @RequestBody OpenAccountRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.open(userId, request));
    }

    /** From one of the caller's accounts; returns it with its new balance. */
    @PostMapping("/transfer")
    public Account transfer(@RequestHeader(USER) Long userId, @Valid @RequestBody TransferRequest request) {
        return service.transfer(userId, request);
    }
}
