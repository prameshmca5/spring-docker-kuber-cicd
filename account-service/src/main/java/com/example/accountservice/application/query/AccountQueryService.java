package com.example.accountservice.application.query;

import com.example.accountservice.api.MovementView;
import com.example.accountservice.infrastructure.persistence.AccountRepository;
import com.example.accountservice.infrastructure.persistence.MovementRepository;
import com.example.platform.security.Caller;
import com.example.platform.web.BankingException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Read-only queries — no mutations, no events, no idempotency keys.
 * Returns read models rather than domain entities.
 */
@Service
@Transactional(readOnly = true)
public class AccountQueryService {

    private final AccountRepository accounts;
    private final MovementRepository movements;

    public AccountQueryService(AccountRepository accounts, MovementRepository movements) {
        this.accounts  = accounts;
        this.movements = movements;
    }

    public List<AccountSummary> listSummaries(Caller caller) {
        return accounts.findByCustomerIdOrderByIdAsc(caller.id())
                .stream().map(AccountSummary::from).toList();
    }

    public AccountSummary getSummary(Long id, Caller caller) {
        return accounts.findById(id)
                .filter(a -> a.isOwnedBy(caller.id()))
                .map(AccountSummary::from)
                .orElseThrow(() -> new BankingException.NotFound("Account " + id + " not found"));
    }

    public List<MovementView> movementHistory(Caller caller, int limit) {
        return movements
                .findByCustomerIdOrderByCreatedAtDescIdDesc(caller.id(),
                        PageRequest.of(0, Math.min(Math.max(limit, 1), 200)))
                .stream().map(MovementView::of).toList();
    }
}
