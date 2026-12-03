package com.example.accountservice.api;

import com.example.accountservice.domain.Movement;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** One entry of the caller's transfer history (including blocked attempts and why). */
public record MovementView(Long id, String reference, String kind, String status, String fromAccountNumber,
                           String toAccountNumber, BigDecimal amount, String description, List<String> reasons,
                           LocalDateTime createdAt) {
    public static MovementView of(Movement m) {
        return new MovementView(m.getId(), m.getReference(), m.getKind().name(), m.getStatus().name(), m.getFromNumber(),
                m.getToNumber(), m.getAmount(), m.getDescription(), m.reasonList(), m.getCreatedAt());
    }
}
