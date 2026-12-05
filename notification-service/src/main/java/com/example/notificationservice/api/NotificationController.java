package com.example.notificationservice.api;

import com.example.notificationservice.application.NotificationService;
import com.example.notificationservice.domain.Notification;
import com.example.platform.security.Caller;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {
    private final NotificationService notifications;

    public NotificationController(NotificationService notifications) {
        this.notifications = notifications;
    }

    /** The caller's own notifications only (another customer's: 403), newest first. */
    @GetMapping("/{customerId}")
    public List<Notification> getNotifications(Caller caller, @PathVariable Long customerId) {
        return notifications.forCustomer(caller, customerId);
    }
}
