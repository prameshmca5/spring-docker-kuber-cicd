package com.example.paymentservice.api;

import com.example.paymentservice.application.PaymentService;
import com.example.paymentservice.domain.Payment;
import com.example.paymentservice.domain.SagaStep;
import com.example.platform.idempotency.Idempotency;
import com.example.platform.security.Caller;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** The caller's bill payments. Scheduling accepts an Idempotency-Key header. */
@RestController
@RequestMapping("/api/v1/payments")
public class PaymentController {
    private final PaymentService payments;
    private final Idempotency idempotency;

    public PaymentController(PaymentService payments, Idempotency idempotency) {
        this.payments = payments;
        this.idempotency = idempotency;
    }

    @GetMapping
    public List<Payment> list(Caller caller) {
        return payments.list(caller);
    }

    @GetMapping("/{id}")
    public Payment get(Caller caller, @PathVariable Long id) {
        return payments.get(caller, id);
    }

    @PostMapping
    public ResponseEntity<?> schedule(Caller caller, @RequestHeader(value = Idempotency.HEADER, required = false) String key,
                                      @Valid @RequestBody SchedulePaymentRequest r) {
        return idempotency.execute("payment:" + caller.id(), key, r, () -> ResponseEntity.status(HttpStatus.CREATED)
                .body(payments.schedule(caller, r.accountId(), r.billerId(), r.billerName(), r.amount(), r.dueDate())));
    }

    /** The payment's saga steps (debit, settle, refund) with their outcomes. */
    @GetMapping("/{id}/steps")
    public List<SagaStep> steps(Caller caller, @PathVariable Long id) {
        return payments.steps(caller, id);
    }

    /** Cancels a scheduled payment (kept, with status CANCELLED). */
    @DeleteMapping("/{id}")
    public Payment cancel(Caller caller, @PathVariable Long id) {
        return payments.cancel(caller, id);
    }
}
