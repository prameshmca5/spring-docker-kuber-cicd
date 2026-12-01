package com.example.accountservice;

/** A transfer that can't be made as asked (same account, not enough money). */
public class TransferException extends RuntimeException {
    public TransferException(String message) {
        super(message);
    }
}
