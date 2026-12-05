package com.example.accountservice.infrastructure.persistence;

import com.example.accountservice.domain.Movement;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface MovementRepository extends JpaRepository<Movement, Long> {
    Optional<Movement> findByReference(String reference);

    List<Movement> findByCustomerIdOrderByCreatedAtDescIdDesc(Long customerId, Pageable page);

    @Query("select coalesce(sum(m.amount), 0) from Movement m where m.fromAccountId = :account and m.status = 'COMPLETED'"
            + " and m.kind = 'TRANSFER' and m.createdAt >= :since")
    BigDecimal sentSince(Long account, LocalDateTime since);

    @Query("select count(m) from Movement m where m.fromAccountId = :from and m.toAccountId = :to and m.status = 'COMPLETED'"
            + " and m.createdAt >= :since")
    int countToPayeeSince(Long from, Long to, LocalDateTime since);

    @Query("select count(m) > 0 from Movement m where m.customerId = :customer and m.toAccountId = :to and m.status = 'COMPLETED'")
    boolean hasPaid(Long customer, Long to);

    /** Amounts of the last completed transfers from an account, newest first. */
    @Query("select m.amount from Movement m where m.fromAccountId = :account and m.status = 'COMPLETED' and m.kind = 'TRANSFER'"
            + " order by m.createdAt desc")
    List<BigDecimal> recentAmounts(Long account, Pageable page);
}
