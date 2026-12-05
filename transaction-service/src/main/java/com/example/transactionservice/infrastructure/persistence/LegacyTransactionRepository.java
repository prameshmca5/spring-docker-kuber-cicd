package com.example.transactionservice.infrastructure.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface LegacyTransactionRepository extends JpaRepository<LegacyTransaction, Long> {
    @Query("select t from LegacyTransaction t where t.migrated is null or t.migrated = false order by t.id")
    List<LegacyTransaction> notMigrated();
}
