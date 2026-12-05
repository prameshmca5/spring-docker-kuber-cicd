package com.example.transactionservice.application;

import com.example.transactionservice.domain.Direction;
import com.example.transactionservice.domain.Journal;
import com.example.transactionservice.infrastructure.persistence.JournalRepository;
import com.example.transactionservice.infrastructure.persistence.LegacyTransaction;
import com.example.transactionservice.infrastructure.persistence.LegacyTransactionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.ZoneId;
import java.util.List;

/**
 * One-time move of the pre-ledger history (single-sided bank_transactions
 * rows) into balanced journals: each row against EXTERNAL:MIGRATION. Keeps
 * customers' history and makes the ledger match the balances they produced.
 * Rows are flagged as migrated, so it runs once.
 */
@Component
public class LegacyMigration implements ApplicationRunner {
    static final String MIGRATION = "EXTERNAL:MIGRATION";
    private static final Logger log = LoggerFactory.getLogger(LegacyMigration.class);
    private final LegacyTransactionRepository legacy;
    private final JournalRepository journals;

    public LegacyMigration(LegacyTransactionRepository legacy, JournalRepository journals) {
        this.legacy = legacy;
        this.journals = journals;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        List<LegacyTransaction> rows = legacy.notMigrated();
        int moved = 0;
        for (LegacyTransaction t : rows) {
            String id = "LEGACY-" + t.getId();
            if (!journals.existsByJournalId(id) && t.getAmount() != null && t.getAmount() > 0 && t.getAccountId() != null) {
                BigDecimal amount = BigDecimal.valueOf(t.getAmount()).setScale(2, java.math.RoundingMode.HALF_UP);
                Direction side = "CREDIT".equals(t.getType()) ? Direction.CREDIT : Direction.DEBIT;
                Direction other = side == Direction.CREDIT ? Direction.DEBIT : Direction.CREDIT;
                journals.save(Journal.post(id, "MIGRATED", t.getDescription(),
                        t.getTimestamp() == null ? null : t.getTimestamp().atZone(ZoneId.systemDefault()).toInstant(),
                        List.of(new Journal.Line("ACC:" + t.getAccountId(), t.getAccountId(), side, amount),
                                new Journal.Line(MIGRATION, null, other, amount))));
                moved++;
            }
            t.markMigrated();
        }
        if (!rows.isEmpty()) {
            log.info("Migrated {} of {} legacy transactions into the ledger", moved, rows.size());
        }
    }
}
