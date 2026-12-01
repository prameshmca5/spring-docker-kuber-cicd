package com.example.platform.outbox;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

public interface OutboxRepository extends JpaRepository<OutboxEvent, Long> {
    List<OutboxEvent> findTop100BySentAtIsNullOrderByIdAsc();

    long countBySentAtIsNull();

    @Modifying
    @Transactional
    @Query("delete from OutboxEvent e where e.sentAt < :before")
    int deleteSentBefore(Instant before);
}
