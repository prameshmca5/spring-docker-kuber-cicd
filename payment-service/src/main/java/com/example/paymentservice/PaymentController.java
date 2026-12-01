package com.example.paymentservice;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Payments of the caller's own accounts only. X-User-Id is set by the gateway
 * from the verified JWT; which accounts the caller owns comes from
 * account-service. Another customer's payment or account answers 404.
 */
@RestController
@RequestMapping("/api/v1/payments")
public class PaymentController {
    static final String USER = "X-User-Id";
    private static final Logger log = LoggerFactory.getLogger(PaymentController.class);
    private static final String TOPIC = "payment.created";

    private final PaymentRepository repository;
    private final KafkaTemplate<String, NotificationEvent> kafkaTemplate;
    private final AccountClient accounts;

    public PaymentController(PaymentRepository repository,
            KafkaTemplate<String, NotificationEvent> kafkaTemplate, AccountClient accounts) {
        this.repository = repository;
        this.kafkaTemplate = kafkaTemplate;
        this.accounts = accounts;
    }

    @GetMapping
    public ResponseEntity<List<Payment>> getAll(@RequestHeader(USER) Long userId) {
        Set<Long> owned = ownedBy(userId);
        List<Payment> payments = owned.isEmpty() ? List.of() : repository.findByAccountIdIn(owned);
        log.debug("Found {} payments for user {}", payments.size(), userId);
        return ResponseEntity.ok(payments);
    }

    @GetMapping("/{id}")
    public ResponseEntity<Payment> getById(@RequestHeader(USER) Long userId, @PathVariable Long id) {
        return findOwned(userId, id).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping
    public ResponseEntity<?> create(@RequestHeader(USER) Long userId, @RequestBody CreatePaymentRequest request) {
        if (request.accountId() == null || !ownedBy(userId).contains(request.accountId())) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", "Account " + request.accountId() + " not found"));
        }
        Payment saved = repository.save(request.toEntity());
        log.info("Payment created with ID: {}", saved.getId());

        NotificationEvent event = new NotificationEvent(
                userId,
                "PAYMENT_CREATED",
                String.format("Payment of amount %.2f processed successfully", saved.getAmount()));
        kafkaTemplate.send(TOPIC, String.valueOf(saved.getId()), event);
        log.info("Published PAYMENT_CREATED event to topic '{}' for user {}", TOPIC, userId);
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@RequestHeader(USER) Long userId, @PathVariable Long id) {
        if (findOwned(userId, id).isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        repository.deleteById(id);
        log.info("Payment deleted with ID: {}", id);
        return ResponseEntity.noContent().build();
    }

    private java.util.Optional<Payment> findOwned(Long userId, Long id) {
        return repository.findById(id).filter(p -> ownedBy(userId).contains(p.getAccountId()));
    }

    private Set<Long> ownedBy(Long userId) {
        return accounts.accountsOf(userId).stream().map(AccountClient.AccountRef::id).collect(Collectors.toSet());
    }

    /** No X-User-Id: the request didn't come through the gateway's JWT check. */
    @ExceptionHandler(MissingRequestHeaderException.class)
    public ResponseEntity<Map<String, String>> anonymous(MissingRequestHeaderException ex) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("message", "Sign in required"));
    }
}
