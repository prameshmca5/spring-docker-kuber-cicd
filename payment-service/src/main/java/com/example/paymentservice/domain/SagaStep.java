package com.example.paymentservice.domain;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/** One step of a payment's saga, for the audit trail (GET /api/v1/payments/{id}/steps). */
@Entity
@Table(name = "payment_saga_step", indexes = @Index(name = "ix_step_payment", columnList = "paymentId,id"))
public class SagaStep {
    public enum Step { DEBIT, SETTLE, REFUND }

    public enum Outcome { DONE, REJECTED, RETRY }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private Long paymentId;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Step step;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Outcome outcome;
    @Column(length = 200)
    private String detail;
    private LocalDateTime at = LocalDateTime.now();

    protected SagaStep() {
    }

    public SagaStep(Long paymentId, Step step, Outcome outcome, String detail) {
        this.paymentId = paymentId;
        this.step = step;
        this.outcome = outcome;
        this.detail = detail == null ? null : detail.substring(0, Math.min(200, detail.length()));
    }

    public Long getId() { return id; }
    public Long getPaymentId() { return paymentId; }
    public Step getStep() { return step; }
    public Outcome getOutcome() { return outcome; }
    public String getDetail() { return detail; }
    public LocalDateTime getAt() { return at; }
}
