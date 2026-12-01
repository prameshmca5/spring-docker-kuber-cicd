package com.example.accountservice;

/** The caller asked for another customer's data. */
public class ForbiddenException extends RuntimeException {
    public ForbiddenException(String message) {
        super(message);
    }
}
