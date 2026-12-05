package com.example.transactionservice.api;

import com.example.platform.security.Caller;
import com.example.transactionservice.application.LedgerService;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** The caller's account history, read from the ledger. Written only by Kafka postings (no POST). */
@RestController
@RequestMapping("/api/v1/transactions")
public class TransactionController {
    private final LedgerService ledger;

    public TransactionController(LedgerService ledger) {
        this.ledger = ledger;
    }

    /** ?accountId=1,2 (must be the caller's), or all the caller's accounts; newest first. */
    @GetMapping
    public List<TransactionView> list(Caller caller, @RequestParam(required = false) List<Long> accountId) {
        return ledger.history(caller, accountId).stream().map(TransactionView::of).toList();
    }
}
