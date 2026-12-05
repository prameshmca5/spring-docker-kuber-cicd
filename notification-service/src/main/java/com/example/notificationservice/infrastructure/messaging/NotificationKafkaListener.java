package com.example.notificationservice.infrastructure.messaging;

import com.example.notificationservice.application.NotificationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Events from account-service and payment-service (sent through their outboxes). */
@Component
public class NotificationKafkaListener {
    private static final Logger log = LoggerFactory.getLogger(NotificationKafkaListener.class);
    private final NotificationService notifications;

    public NotificationKafkaListener(NotificationService notifications) {
        this.notifications = notifications;
    }

    @KafkaListener(topics = {"account.created", "transaction.created", "payment.created"}, groupId = "notification-group")
    public void handleNotificationEvent(NotificationEvent event) {
        log.info("Received Kafka Event: topic={}, customerId={}, message={}", event.eventType(), event.customerId(), event.message());
        notifications.record(event);
    }
}
