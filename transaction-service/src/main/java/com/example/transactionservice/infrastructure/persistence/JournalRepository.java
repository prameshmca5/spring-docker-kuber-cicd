package com.example.transactionservice.infrastructure.persistence;

import com.example.transactionservice.domain.Journal;
import org.springframework.data.jpa.repository.JpaRepository;

public interface JournalRepository extends JpaRepository<Journal, Long> {
    boolean existsByJournalId(String journalId);
}
