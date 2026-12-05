package com.example.accountservice.application;

import com.example.accountservice.domain.Account;
import com.example.accountservice.domain.AccountType;
import com.example.accountservice.domain.LedgerPosting;
import com.example.accountservice.domain.Movement;
import com.example.accountservice.infrastructure.messaging.Events;
import com.example.accountservice.infrastructure.persistence.AccountRepository;
import com.example.accountservice.infrastructure.persistence.MovementRepository;
import com.example.platform.security.Caller;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Domain write operations: opening accounts, deposits. Read queries live in AccountQueryService. */
@Service
public class AccountService {
    private static final Logger log = LoggerFactory.getLogger(AccountService.class);
    private final AccountRepository  accounts;
    private final MovementRepository movements;
    private final Events             events;
    private final SecureRandom       random = new SecureRandom();

    public AccountService(AccountRepository accounts, MovementRepository movements, Events events) {
        this.accounts  = accounts;
        this.movements = movements;
        this.events    = events;
    }

    public Account get(Long id, Caller caller) {
        return accounts.findById(id)
                .filter(a -> a.isOwnedBy(caller.id()))
                .orElseThrow(() -> new com.example.platform.web.BankingException.NotFound("Account " + id + " not found"));
    }

    public List<Account> list(Caller caller) {
        return accounts.findByCustomerIdOrderByIdAsc(caller.id());
    }

    public List<Movement> history(Caller caller, int limit) {
        return movements.findByCustomerIdOrderByCreatedAtDescIdDesc(caller.id(),
                PageRequest.of(0, Math.min(Math.max(limit, 1), 200)));
    }

    @Transactional
    public Account open(Caller caller, AccountType type, BigDecimal initialDeposit) {
        Account account = accounts.save(new Account(caller.id(), type, newAccountNumber()));
        if (initialDeposit != null && initialDeposit.signum() > 0) {
            account.credit(initialDeposit);
            String reference = "DEP-" + UUID.randomUUID();
            movements.save(new Movement(reference, Movement.Kind.DEPOSIT, Movement.Status.COMPLETED,
                    caller.id(), null, account, null, initialDeposit, "Opening deposit", List.of()));
            events.postToLedger(LedgerPosting.deposit(reference, account, initialDeposit, "Opening deposit"));
        }
        events.accountOpened(account.getId(), account.getAccountNumber(),
                type.name(), caller.id());
        events.notify(Events.ACCOUNT_CREATED, caller.id(), "ACCOUNT_CREATED",
                String.format(Locale.ROOT, "Your %s account %s is open",
                        type.name().toLowerCase(Locale.ROOT), account.getAccountNumber()));
        log.info("Opened {} account {} for customer {}", type, account.getAccountNumber(), caller.id());
        return account;
    }

    private String newAccountNumber() {
        String number;
        do {
            number = String.format(Locale.ROOT, "CB%010d",
                    Math.floorMod(random.nextLong(), 10_000_000_000L));
        } while (accounts.existsByAccountNumber(number));
        return number;
    }
}
