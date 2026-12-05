package com.example.accountservice.domain;

import java.math.BigDecimal;

/** Account products and their transfer limits (rupees). */
public enum AccountType {
    SAVINGS(new BigDecimal("100000"), new BigDecimal("200000")),
    SALARY(new BigDecimal("100000"), new BigDecimal("200000")),
    CURRENT(new BigDecimal("500000"), new BigDecimal("1000000"));

    private final BigDecimal perTransferLimit;
    private final BigDecimal dailyLimit;

    AccountType(BigDecimal perTransferLimit, BigDecimal dailyLimit) {
        this.perTransferLimit = perTransferLimit;
        this.dailyLimit = dailyLimit;
    }

    public BigDecimal perTransferLimit() { return perTransferLimit; }

    public BigDecimal dailyLimit() { return dailyLimit; }
}
