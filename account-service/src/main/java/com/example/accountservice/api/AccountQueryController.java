package com.example.accountservice.api;

import com.example.accountservice.application.query.AccountQueryService;
import com.example.accountservice.application.query.AccountSummary;
import com.example.platform.security.Caller;
import com.example.platform.web.ApiVersion;
import com.example.platform.web.BankingException;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Query side — read-only GET endpoints.
 * Returns AccountSummary read models, never domain entities.
 */
@RestController
@RequestMapping("/api/v1/accounts")
@ApiVersion("v1")
public class AccountQueryController {

    private final AccountQueryService queries;

    public AccountQueryController(AccountQueryService queries) {
        this.queries = queries;
    }

    @GetMapping
    public List<AccountSummary> list(Caller caller,
                                     @RequestParam(required = false) Long customerId) {
        if (customerId != null && !caller.is(customerId))
            throw new BankingException.Forbidden("You can only see your own accounts");
        return queries.listSummaries(caller);
    }

    @GetMapping("/{id}")
    public AccountSummary get(Caller caller, @PathVariable Long id) {
        return queries.getSummary(id, caller);
    }

    @GetMapping("/transfers")
    public List<MovementView> history(Caller caller,
                                      @RequestParam(defaultValue = "50") int limit) {
        return queries.movementHistory(caller, limit);
    }
}
