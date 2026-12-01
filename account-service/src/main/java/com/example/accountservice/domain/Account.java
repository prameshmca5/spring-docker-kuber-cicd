package com.example.accountservice.domain;

import com.example.platform.web.BankingException;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;

/**
 * A customer's account. The balance only changes through {@link #debit} and
 * {@link #credit}; @Version makes concurrent changes fail (and be retried)
 * instead of overwriting each other.
 */
@Entity
@Table(name = "accounts")
public class Account {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long customerId;
    @Column(precision = 19, scale = 2)
    private BigDecimal balance;
    private String accountType;
    /** Customer-facing number used for transfers (e.g. CB4821093377). */
    @Column(unique = true)
    private String accountNumber;
    private LocalDateTime createdAt = LocalDateTime.now();
    /** Optimistic lock. The default fills rows that existed before the column. */
    @Version
    @Column(columnDefinition = "bigint default 0")
    private Long version;

    protected Account() {
    }

    public Account(Long customerId, AccountType type, String accountNumber) {
        this.customerId = customerId;
        this.accountType = type.name();
        this.accountNumber = accountNumber;
        this.balance = BigDecimal.ZERO.setScale(2);
    }

    public boolean isOwnedBy(Long customer) {
        return customerId != null && customerId.equals(customer);
    }

    public AccountType type() {
        return AccountType.valueOf(accountType);
    }

    public void debit(BigDecimal amount) {
        requirePositive(amount);
        if (balance.compareTo(amount) < 0) {
            throw new BankingException.RuleViolation("Insufficient funds",
                    List.of("Available balance is " + balance.setScale(2, RoundingMode.HALF_UP)));
        }
        balance = balance.subtract(amount);
    }

    public void credit(BigDecimal amount) {
        requirePositive(amount);
        balance = balance.add(amount);
    }

    private static void requirePositive(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("Amount must be positive");
        }
    }

    public Long getId() { return id; }
    public Long getCustomerId() { return customerId; }
    public BigDecimal getBalance() { return balance; }
    public String getAccountType() { return accountType; }
    public String getAccountNumber() { return accountNumber; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public Long getVersion() { return version; }
}
