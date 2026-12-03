package com.example.accountservice.application.command;

import com.example.accountservice.application.AccountService;
import com.example.accountservice.application.TransferService;
import com.example.accountservice.application.query.AccountSummary;
import com.example.accountservice.domain.AccountType;
import com.example.platform.metrics.BankingMetrics;
import com.example.platform.security.Caller;
import com.example.platform.web.BankingException;
import io.micrometer.core.instrument.Timer;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

/**
 * Command side — delegates to domain services, records metrics.
 * Returns AccountSummary (read model), never raw entities.
 */
@Service
public class AccountCommandService {

    private final AccountService domain;
    private final TransferService transferDomain;
    private final BankingMetrics  metrics;

    public AccountCommandService(AccountService domain, TransferService transferDomain,
                                 BankingMetrics metrics) {
        this.domain         = domain;
        this.transferDomain = transferDomain;
        this.metrics        = metrics;
    }

    public AccountSummary open(Caller caller, AccountType type, BigDecimal initialDeposit) {
        AccountSummary summary = AccountSummary.from(domain.open(caller, type, initialDeposit));
        metrics.accountOpened().increment();
        return summary;
    }

    /** Returns the source account summary after a successful transfer. */
    public AccountSummary transfer(Caller caller, Long fromId, String toNumber,
                                   BigDecimal amount, String description) {
        Timer.Sample sample = metrics.startTransferSample();
        try {
            AccountSummary result = AccountSummary.from(
                    transferDomain.transfer(caller, fromId, toNumber, amount, description).from());
            metrics.transferCompleted().increment();
            return result;
        } catch (BankingException.RuleViolation e) {
            metrics.transferBlocked().increment();
            throw e;
        } finally {
            metrics.stopTransferSample(sample);
        }
    }
}
