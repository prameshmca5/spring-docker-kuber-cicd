package com.example.platform.idempotency;

import com.example.platform.web.BankingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.function.Supplier;

/**
 * Idempotency-Key support: the first request with a key runs and its
 * response is stored; repeats with the same key and body get that stored
 * response without running again (a retried transfer never moves money
 * twice). The same key with a different body: 422. A repeat while the first
 * is still running: 409. Failed requests are not stored, so they can be
 * retried. Keys are kept 24 hours, per scope (e.g. "transfer:<customer>").
 */
public class Idempotency {
    public static final String HEADER = "Idempotency-Key";
    private final IdempotencyRepository repository;
    private final ObjectMapper mapper;
    private final TransactionTemplate newTx;

    public Idempotency(IdempotencyRepository repository, ObjectMapper mapper, PlatformTransactionManager tm) {
        this.repository = repository;
        this.mapper = mapper;
        this.newTx = new TransactionTemplate(tm);
        this.newTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public ResponseEntity<?> execute(String scope, String key, Object request, Supplier<ResponseEntity<?>> action) {
        if (key == null || key.isBlank()) {
            return action.get();
        }
        if (key.length() > 100) {
            throw new BankingException.RuleViolation("Idempotency-Key is too long (max 100)", java.util.List.of());
        }
        String hash = hash(request);
        IdempotencyRecord existing = repository.findByScopeAndIdemKey(scope, key).orElse(null);
        if (existing != null) {
            return replay(existing, hash);
        }
        IdempotencyRecord reserved;
        try {
            reserved = newTx.execute(s -> repository.saveAndFlush(new IdempotencyRecord(scope, key, hash)));
        } catch (DataIntegrityViolationException raced) {
            return replay(repository.findByScopeAndIdemKey(scope, key).orElseThrow(() -> raced), hash);
        }
        try {
            ResponseEntity<?> response = action.get();
            String body = mapper.writeValueAsString(response.getBody());
            newTx.executeWithoutResult(s -> {
                IdempotencyRecord r = repository.findById(reserved.getId()).orElseThrow();
                r.complete(response.getStatusCode().value(), body);
                repository.save(r);
            });
            return response;
        } catch (RuntimeException e) {
            newTx.executeWithoutResult(s -> repository.deleteById(reserved.getId()));
            throw e;
        } catch (Exception e) {
            newTx.executeWithoutResult(s -> repository.deleteById(reserved.getId()));
            throw new IllegalStateException(e);
        }
    }

    private ResponseEntity<?> replay(IdempotencyRecord record, String hash) {
        if (!record.getRequestHash().equals(hash)) {
            throw new BankingException.RuleViolation("Idempotency-Key was already used for a different request", java.util.List.of());
        }
        if (record.getStatus() == 0) {
            throw new BankingException.Conflict("A request with this Idempotency-Key is still being processed");
        }
        try {
            JsonNode body = mapper.readTree(record.getBody());
            return ResponseEntity.status(record.getStatus()).header("Idempotent-Replay", "true").body(body);
        } catch (Exception e) {
            throw new IllegalStateException("Stored idempotent response is unreadable", e);
        }
    }

    String hash(Object request) {
        try {
            byte[] json = mapper.writeValueAsBytes(request);
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(json));
        } catch (NoSuchAlgorithmException | com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    @Scheduled(fixedDelayString = "PT1H", initialDelayString = "PT10M")
    public int purge() {
        return repository.deleteCreatedBefore(Instant.now().minus(Duration.ofHours(24)));
    }
}
