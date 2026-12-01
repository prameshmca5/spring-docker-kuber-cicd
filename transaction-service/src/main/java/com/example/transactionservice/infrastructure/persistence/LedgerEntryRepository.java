package com.example.transactionservice.infrastructure.persistence;

import com.example.transactionservice.domain.LedgerEntry;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;

public interface LedgerEntryRepository extends JpaRepository<LedgerEntry, Long> {

    @Query("select e from LedgerEntry e join fetch e.journal where e.accountId in :accountIds order by e.occurredAt desc, e.id desc")
    List<LedgerEntry> history(Collection<Long> accountIds);

    /** Ledger balance per customer account: credits minus debits. */
    @Query("select e.accountId as accountId, sum(case when e.direction = com.example.transactionservice.domain.Direction.CREDIT"
            + " then e.amount else -e.amount end) as balance from LedgerEntry e where e.accountId is not null group by e.accountId")
    List<AccountBalance> balances();

    interface AccountBalance {
        Long getAccountId();
        BigDecimal getBalance();
    }
}
