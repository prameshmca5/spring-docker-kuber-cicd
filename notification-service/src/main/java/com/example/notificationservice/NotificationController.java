package com.example.notificationservice;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {

    private final NotificationRepository notificationRepository;

    public NotificationController(NotificationRepository notificationRepository) {
        this.notificationRepository = notificationRepository;
    }

    /**
     * The caller's own notifications only: customerId must match X-User-Id,
     * which the gateway sets from the verified JWT.
     */
    @GetMapping("/{customerId}")
    public ResponseEntity<List<Notification>> getNotifications(@RequestHeader(value = "X-User-Id", required = false) Long userId,
                                                               @PathVariable Long customerId) {
        if (userId == null) {
            return ResponseEntity.status(401).build();
        }
        if (!userId.equals(customerId)) {
            return ResponseEntity.status(403).build();
        }
        // Find all notifications and filter by customerId (normally you'd put a finder
        // in repository, doing this for speed since repo is minimal)
        List<Notification> customerNotifications = notificationRepository.findAll()
                .stream()
                .filter(n -> n.getCustomerId().equals(customerId))
                .sorted((n1, n2) -> n2.getTimestamp().compareTo(n1.getTimestamp())) // Newest first
                .collect(Collectors.toList());

        return ResponseEntity.ok(customerNotifications);
    }
}
