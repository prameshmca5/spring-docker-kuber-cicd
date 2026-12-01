package com.example.paymentservice.domain;

import com.example.platform.web.BankingException;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * A bill payment, driven by the bill-payment saga (application/PaymentSaga):
 *
 *   SCHEDULED ─debit─► DEBITED ─settle with biller─► PAID
 *       │                 │ biller rejects / stays unavailable
 *       ▼                 ▼
 *     FAILED        REFUND_PENDING ─refund (compensation)─► REFUNDED
 *   (no money moved)
 *
 * CANCELLED: by the customer while still SCHEDULED. Every transition checks
 * the current state, so a step can't run twice or out of order. Status is a
 * string so rows from before the saga still load.
 */
@Entity
@Table(name = "payments", indexes = @Index(name = "ix_payment_due", columnList = "status,dueDate"))
public class Payment {
    public static final String SCHEDULED = "SCHEDULED";
    public static final String PAID = "PAID";
    public static final String FAILED = "FAILED";
    public static final String CANCELLED = "CANCELLED";
    public static final String DEBITED = "DEBITED";
    public static final String REFUND_PENDING = "REFUND_PENDING";
    public static final String REFUNDED = "REFUNDED";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long accountId;
    private Long customerId;
    @Column(length = 40)
    private String billerId;
    @Column(length = 80)
    private String billerName;
    @Column(precision = 19, scale = 2)
    private BigDecimal amount;
    private LocalDate dueDate;
    @Column(length = 20)
    private String status;
    @Column(length = 200)
    private String failureReason;
    private LocalDateTime paidAt;
    /** The biller's confirmation id once settled. */
    @Column(length = 64)
    private String billerReference;
    /** Settlement attempts while the biller was unavailable. */
    @Column(columnDefinition = "int default 0")
    private Integer attempts = 0;
    private LocalDateTime createdAt = LocalDateTime.now();
    @Version
    @Column(columnDefinition = "bigint default 0")
    private Long version;

    protected Payment() {
    }

    public Payment(Long customerId, Long accountId, String billerId, String billerName, BigDecimal amount, LocalDate dueDate) {
        this.customerId = customerId;
        this.accountId = accountId;
        this.billerId = billerId;
        this.billerName = billerName;
        this.amount = amount;
        this.dueDate = dueDate;
        this.status = SCHEDULED;
    }

    public boolean isScheduled() {
        return SCHEDULED.equals(status);
    }

    public boolean isDue(LocalDate today) {
        return isScheduled() && (dueDate == null || !dueDate.isAfter(today));
    }

    /** Saga step 1 done: the account was debited. */
    public void markDebited() {
        require(SCHEDULED);
        status = DEBITED;
    }

    /** Step 1 refused (e.g. insufficient funds): nothing was debited. */
    public void markFailed(String reason) {
        require(SCHEDULED);
        status = FAILED;
        failureReason = trim(reason);
    }

    /** Step 2 done: the biller confirmed. */
    public void markPaid(LocalDateTime at, String confirmation) {
        require(DEBITED);
        status = PAID;
        paidAt = at;
        billerReference = confirmation;
        failureReason = null;
    }

    /** Step 2 failed for good: money was taken, so it must be given back. */
    public void markRefundPending(String reason) {
        require(DEBITED);
        status = REFUND_PENDING;
        failureReason = trim(reason);
    }

    /** Compensation done: the account was credited back. */
    public void markRefunded() {
        require(REFUND_PENDING);
        status = REFUNDED;
    }

    /** The biller was unavailable; returns the number of attempts so far. */
    public int recordUnavailable() {
        attempts = (attempts == null ? 0 : attempts) + 1;
        return attempts;
    }

    public void cancel() {
        if (!isScheduled()) {
            throw new BankingException.Conflict("Only scheduled payments can be cancelled (this one is " + status + ")");
        }
        status = CANCELLED;
    }

    /** Rows from before payments had an owner get it from the account. */
    public void assignCustomer(Long customer) {
        if (customerId == null) {
            customerId = customer;
        }
    }

    private void require(String expected) {
        if (!expected.equals(status)) {
            throw new IllegalStateException("Payment " + id + " is " + status + ", not " + expected);
        }
    }

    private static String trim(String reason) {
        return reason == null ? null : reason.substring(0, Math.min(200, reason.length()));
    }

    public String label() {
        return billerName == null ? "Bill payment" : billerName;
    }

    public Long getId() { return id; }
    public Long getAccountId() { return accountId; }
    public Long getCustomerId() { return customerId; }
    public String getBillerId() { return billerId; }
    public String getBillerName() { return billerName; }
    public BigDecimal getAmount() { return amount; }
    public LocalDate getDueDate() { return dueDate; }
    public String getStatus() { return status; }
    public String getFailureReason() { return failureReason; }
    public LocalDateTime getPaidAt() { return paidAt; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public String getBillerReference() { return billerReference; }
    public int getAttempts() { return attempts == null ? 0 : attempts; }
}
