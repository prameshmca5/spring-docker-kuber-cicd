package com.example.transactionservice;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/transactions")
public class TransactionController {
    private static final Comparator<BankTransaction> NEWEST_FIRST =
            Comparator.comparing(BankTransaction::getTimestamp).reversed().thenComparing(BankTransaction::getId, Comparator.reverseOrder());

    private final TransactionRepository repository;

    public TransactionController(TransactionRepository repository) {
        this.repository = repository;
    }

    /** History of the given accounts (?accountId=1&accountId=2), or all, newest first. */
    @GetMapping
    public List<BankTransaction> list(@RequestParam(required = false) List<Long> accountId) {
        List<BankTransaction> all = accountId == null || accountId.isEmpty()
                ? repository.findAll()
                : repository.findByAccountIdIn(accountId);
        return all.stream().sorted(NEWEST_FIRST).toList();
    }

    @GetMapping("/{id}")
    public ResponseEntity<BankTransaction> get(@PathVariable Long id) {
        return repository.findById(id).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping
    public ResponseEntity<BankTransaction> record(@Valid @RequestBody TransactionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(repository.save(request.toEntity()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> invalid(MethodArgumentNotValidException ex) {
        String message = ex.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getDefaultMessage).sorted().collect(Collectors.joining("; "));
        return ResponseEntity.badRequest().body(Map.of("message", message));
    }
}
