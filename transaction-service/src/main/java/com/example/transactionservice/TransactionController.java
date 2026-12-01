package com.example.transactionservice;

import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Reads are for the caller's own accounts only (X-User-Id, set by the gateway
 * from the verified JWT; ownership comes from account-service). Recording is
 * internal: account-service calls POST directly inside the cluster, and any
 * request that came through the gateway (it carries X-User-Id) is refused, so
 * customers can't create credits for themselves.
 */
@RestController
@RequestMapping("/api/v1/transactions")
public class TransactionController {
    static final String USER = "X-User-Id";
    private static final Logger log = LoggerFactory.getLogger(TransactionController.class);
    private static final Comparator<BankTransaction> NEWEST_FIRST =
            Comparator.comparing(BankTransaction::getTimestamp).reversed().thenComparing(BankTransaction::getId, Comparator.reverseOrder());

    private final TransactionRepository repository;
    private final AccountClient accounts;

    public TransactionController(TransactionRepository repository, AccountClient accounts) {
        this.repository = repository;
        this.accounts = accounts;
    }

    /** History of the caller's accounts (all, or ?accountId=1,2), newest first. */
    @GetMapping
    public List<BankTransaction> list(@RequestHeader(USER) Long userId, @RequestParam(required = false) List<Long> accountId) {
        Set<Long> owned = ownedBy(userId);
        Set<Long> wanted = accountId == null || accountId.isEmpty() ? owned : new HashSet<>(accountId);
        if (!owned.containsAll(wanted)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can only see your own accounts");
        }
        if (wanted.isEmpty()) {
            return List.of();
        }
        return repository.findByAccountIdIn(wanted).stream().sorted(NEWEST_FIRST).toList();
    }

    @GetMapping("/{id}")
    public ResponseEntity<BankTransaction> get(@RequestHeader(USER) Long userId, @PathVariable Long id) {
        return repository.findById(id)
                .filter(t -> ownedBy(userId).contains(t.getAccountId()))
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping
    public ResponseEntity<BankTransaction> record(@RequestHeader(value = USER, required = false) Long viaGateway,
                                                  @Valid @RequestBody TransactionRequest request) {
        if (viaGateway != null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Transactions are recorded by account-service only");
        }
        BankTransaction saved = repository.save(request.toEntity());
        log.info("Recorded {} {} on account {}", saved.getType(), saved.getAmount(), saved.getAccountId());
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    private Set<Long> ownedBy(Long userId) {
        return accounts.accountsOf(userId).stream().map(AccountClient.AccountRef::id).collect(Collectors.toSet());
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> status(ResponseStatusException ex) {
        return ResponseEntity.status(ex.getStatusCode()).body(Map.of("message", String.valueOf(ex.getReason())));
    }

    /** No X-User-Id on a read: the request didn't come through the gateway's JWT check. */
    @ExceptionHandler(MissingRequestHeaderException.class)
    public ResponseEntity<Map<String, String>> anonymous(MissingRequestHeaderException ex) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("message", "Sign in required"));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> invalid(MethodArgumentNotValidException ex) {
        String message = ex.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getDefaultMessage).sorted().collect(Collectors.joining("; "));
        return ResponseEntity.badRequest().body(Map.of("message", message));
    }
}
