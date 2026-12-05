package com.example.platform.idempotency;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;

public interface IdempotencyRepository extends JpaRepository<IdempotencyRecord, Long> {
    Optional<IdempotencyRecord> findByScopeAndIdemKey(String scope, String idemKey);

    @Modifying
    @Transactional
    @Query("delete from IdempotencyRecord r where r.createdAt < :before")
    int deleteCreatedBefore(Instant before);
}
