package com.example.transactionservice.api;

import com.example.transactionservice.application.LedgerService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Ledger health for bank admins (ROLE_ADMIN: platform.security.admin-paths). */
@RestController
@RequestMapping("/api/v1/ledger")
public class LedgerController {
    private final LedgerService ledger;

    public LedgerController(LedgerService ledger) {
        this.ledger = ledger;
    }

    /** Balances vs ledger, and the ledger's own debit = credit check. */
    @GetMapping("/reconciliation")
    public LedgerService.Reconciliation reconciliation() {
        return ledger.reconcile();
    }
}
