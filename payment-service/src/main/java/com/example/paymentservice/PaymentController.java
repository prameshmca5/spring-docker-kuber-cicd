package com.example.paymentservice;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/payments")
public class PaymentController {

    private static final Logger log = LoggerFactory.getLogger(PaymentController.class);
    private static final String TOPIC = "payment.created";

    private final PaymentRepository repository;
    private final KafkaTemplate<String, NotificationEvent> kafkaTemplate;

    public PaymentController(PaymentRepository repository,
            KafkaTemplate<String, NotificationEvent> kafkaTemplate) {
        this.repository = repository;
        this.kafkaTemplate = kafkaTemplate;
        log.info("PaymentController initialized");
    }

    @GetMapping
    public ResponseEntity<List<Payment>> getAll() {
        log.info("GET /api/v1/payments - Fetching all payments");
        List<Payment> payments = repository.findAll();
        log.debug("Found {} payments", payments.size());
        return ResponseEntity.ok(payments);
    }

    @GetMapping("/{id}")
    public ResponseEntity<Payment> getById(@PathVariable Long id) {
        log.info("GET /api/v1/payments/{} - Fetching payment by ID", id);
        return repository.findById(id)
                .map(p -> {
                    log.debug("Payment found with ID: {}", id);
                    return ResponseEntity.ok(p);
                })
                .orElseGet(() -> {
                    log.warn("Payment not found with ID: {}", id);
                    return ResponseEntity.notFound().build();
                });
    }

    @PostMapping
    public ResponseEntity<Payment> create(@RequestBody CreatePaymentRequest request) {
        log.info("POST /api/v1/payments - Creating new payment");
        Payment saved = repository.save(request.toEntity());
        log.info("Payment created with ID: {}", saved.getId());

        // Publish async notification event
        NotificationEvent event = new NotificationEvent(
                saved.getAccountId(),
                "PAYMENT_CREATED",
                String.format("Payment of amount %.2f processed successfully", saved.getAmount()));
        kafkaTemplate.send(TOPIC, String.valueOf(saved.getId()), event);
        log.info("Published PAYMENT_CREATED event to topic '{}' for accountId={}", TOPIC, saved.getAccountId());

        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        log.info("DELETE /api/v1/payments/{} - Deleting payment", id);
        if (!repository.existsById(id)) {
            log.warn("Payment not found for deletion with ID: {}", id);
            return ResponseEntity.notFound().build();
        }
        repository.deleteById(id);
        log.info("Payment deleted with ID: {}", id);
        return ResponseEntity.noContent().build();
    }
}
