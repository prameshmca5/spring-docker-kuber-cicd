package com.example.platform.event;

import java.time.Instant;

/** Envelope for every event the banking domain publishes. */
public record DomainEvent<T>(
        String eventId,
        String eventType,
        Instant occurredAt,
        String traceId,
        T payload) {

    public static <T> DomainEvent<T> of(String type, T payload) {
        return new DomainEvent<>(java.util.UUID.randomUUID().toString(), type, Instant.now(), null, payload);
    }

    public static <T> DomainEvent<T> of(String type, String traceId, T payload) {
        return new DomainEvent<>(java.util.UUID.randomUUID().toString(), type, Instant.now(), traceId, payload);
    }
}
