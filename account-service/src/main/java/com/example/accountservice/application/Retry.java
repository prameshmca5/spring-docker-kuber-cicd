package com.example.accountservice.application;

import com.example.platform.web.BankingException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.OptimisticLockingFailureException;

import java.util.function.Supplier;

/** Retries a transaction that lost an optimistic-lock race (someone changed the same account). */
final class Retry {
    private static final Logger log = LoggerFactory.getLogger(Retry.class);
    static final int ATTEMPTS = 3;

    private Retry() {
    }

    static <T> T onConflict(String what, Supplier<T> action) {
        for (int attempt = 1; ; attempt++) {
            try {
                return action.get();
            } catch (OptimisticLockingFailureException e) {
                if (attempt >= ATTEMPTS) {
                    throw new BankingException.Conflict("The account is busy; please try again");
                }
                log.info("{}: concurrent change, retrying ({}/{})", what, attempt, ATTEMPTS);
            }
        }
    }
}
