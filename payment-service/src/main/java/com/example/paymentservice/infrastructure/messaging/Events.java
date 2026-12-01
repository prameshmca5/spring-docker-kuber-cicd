package com.example.paymentservice.infrastructure.messaging;

import com.example.platform.outbox.Outbox;
import org.springframework.stereotype.Component;

/** Payment notifications, through the transactional outbox. */
@Component
public class Events {
    public static final String PAYMENT_CREATED = "payment.created";
    private final Outbox outbox;

    public Events(Outbox outbox) {
        this.outbox = outbox;
    }

    public void notify(Long customerId, String type, String message) {
        outbox.publish(PAYMENT_CREATED, String.valueOf(customerId), new NotificationEvent(customerId, type, message));
    }
}
