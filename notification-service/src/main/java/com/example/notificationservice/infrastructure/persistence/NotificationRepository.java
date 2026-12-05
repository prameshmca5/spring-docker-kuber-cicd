package com.example.notificationservice.infrastructure.persistence;

import com.example.notificationservice.domain.Notification;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface NotificationRepository extends JpaRepository<Notification, Long> {
    /** A customer's notifications, newest first (was: all rows loaded and filtered in memory). */
    List<Notification> findByCustomerIdOrderByTimestampDescIdDesc(Long customerId);
}
