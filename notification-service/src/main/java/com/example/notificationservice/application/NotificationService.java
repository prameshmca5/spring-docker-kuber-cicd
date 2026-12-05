package com.example.notificationservice.application;

import com.example.notificationservice.domain.Notification;
import com.example.notificationservice.infrastructure.messaging.NotificationEvent;
import com.example.notificationservice.infrastructure.persistence.NotificationRepository;
import com.example.platform.security.Caller;
import com.example.platform.web.BankingException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;

/** Stores notifications from events and serves each customer their own. */
@Service
public class NotificationService {
    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);
    private final NotificationRepository notifications;

    public NotificationService(NotificationRepository notifications) {
        this.notifications = notifications;
    }

    public Notification record(NotificationEvent event) {
        Notification n = new Notification();
        n.setCustomerId(event.customerId());
        n.setMessage(event.message());
        Notification saved = notifications.save(n);
        log.info("Saved notification to database for customer ID: {}", event.customerId());
        return saved;
    }

    public List<Notification> forCustomer(Caller caller, Long customerId) {
        if (!caller.is(customerId)) {
            throw new BankingException.Forbidden("You can only read your own notifications");
        }
        return notifications.findByCustomerIdOrderByTimestampDescIdDesc(customerId);
    }
}
