package com.example.accountservice.domain;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

/**
 * Every attempt to move money: transfers, opening deposits and bill payments,
 * completed or blocked (with the reasons). Source for limits and fraud rules
 * and for the customer's transfer history. reference is unique: the ledger
 * journal id, and the idempotency key of internal debits.
 */
@Entity
@Table(name = "movements", indexes = {
        @Index(name = "ix_movement_from", columnList = "fromAccountId,createdAt"),
        @Index(name = "ix_movement_customer", columnList = "customerId,createdAt")})
public class Movement {
    public enum Kind { TRANSFER, DEPOSIT, BILL_PAYMENT, REFUND }

    public enum Status { COMPLETED, BLOCKED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, unique = true, length = 64)
    private String reference;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Kind kind;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status;
    private Long customerId;
    private Long fromAccountId;
    private String fromNumber;
    private Long toAccountId;
    private String toNumber;
    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;
    @Column(length = 200)
    private String description;
    @Column(length = 500)
    private String reasons;
    private LocalDateTime createdAt = LocalDateTime.now();

    protected Movement() {
    }

    public Movement(String reference, Kind kind, Status status, Long customerId, Account from, Account to,
                    String toNumber, BigDecimal amount, String description, List<String> reasons) {
        this.reference = reference;
        this.kind = kind;
        this.status = status;
        this.customerId = customerId;
        this.fromAccountId = from == null ? null : from.getId();
        this.fromNumber = from == null ? null : from.getAccountNumber();
        this.toAccountId = to == null ? null : to.getId();
        this.toNumber = to != null ? to.getAccountNumber() : toNumber;
        this.amount = amount;
        this.description = description;
        this.reasons = reasons == null || reasons.isEmpty() ? null : String.join("; ", reasons);
    }

    public List<String> reasonList() {
        return reasons == null ? List.of() : Arrays.asList(reasons.split("; "));
    }

    public Long getId() { return id; }
    public String getReference() { return reference; }
    public Kind getKind() { return kind; }
    public Status getStatus() { return status; }
    public Long getCustomerId() { return customerId; }
    public Long getFromAccountId() { return fromAccountId; }
    public String getFromNumber() { return fromNumber; }
    public Long getToAccountId() { return toAccountId; }
    public String getToNumber() { return toNumber; }
    public BigDecimal getAmount() { return amount; }
    public String getDescription() { return description; }
    public String getReasons() { return reasons; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
