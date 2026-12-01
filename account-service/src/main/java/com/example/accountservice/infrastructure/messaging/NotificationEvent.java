package com.example.accountservice.infrastructure.messaging;

/** Message for notification-service (same shape it consumes). */
public record NotificationEvent(Long customerId, String eventType, String message) {
}
