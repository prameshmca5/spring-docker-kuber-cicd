package com.example.accountservice;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/accounts")
public class AccountController {
    private final AccountService service;

    public AccountController(AccountService service) {
        this.service = service;
    }

    /** All accounts, or one customer's with ?customerId=. */
    @GetMapping
    public List<Account> list(@RequestParam(required = false) Long customerId) {
        return service.list(customerId);
    }

    @GetMapping("/{id}")
    public Account get(@PathVariable Long id) {
        return service.get(id);
    }

    @PostMapping
    public ResponseEntity<Account> open(@Valid @RequestBody OpenAccountRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.open(request));
    }

    /** Returns the source account with its new balance. */
    @PostMapping("/transfer")
    public Account transfer(@Valid @RequestBody TransferRequest request) {
        return service.transfer(request);
    }
}
