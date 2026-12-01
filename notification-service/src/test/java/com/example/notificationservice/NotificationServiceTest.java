package com.example.notificationservice;

import com.example.notificationservice.api.NotificationController;
import com.example.notificationservice.application.NotificationService;
import com.example.notificationservice.domain.Notification;
import com.example.notificationservice.infrastructure.messaging.NotificationEvent;
import com.example.notificationservice.infrastructure.messaging.NotificationKafkaListener;
import com.example.notificationservice.infrastructure.persistence.NotificationRepository;
import com.example.platform.security.CallerArgumentResolver;
import com.example.platform.web.PlatformExceptionHandler;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class NotificationServiceTest {
    private final NotificationRepository repository = mock(NotificationRepository.class);
    private final NotificationService service = new NotificationService(repository);

    private static Notification notification(long id, long customerId, String message, LocalDateTime at) {
        Notification n = new Notification();
        n.setId(id);
        n.setCustomerId(customerId);
        n.setMessage(message);
        n.setTimestamp(at);
        return n;
    }

    @Test
    void customersReadOnlyTheirOwnNotifications() throws Exception {
        LocalDateTime t = LocalDateTime.of(2026, 11, 30, 10, 0);
        when(repository.findByCustomerIdOrderByTimestampDescIdDesc(7L)).thenReturn(List.of(
                notification(3, 7, "newer", t.plusHours(1)), notification(1, 7, "older", t)));
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new NotificationController(service))
                .setControllerAdvice(new PlatformExceptionHandler()).setCustomArgumentResolvers(new CallerArgumentResolver()).build();

        mvc.perform(get("/api/v1/notifications/7").header("X-User-Id", "7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].message").value("newer"));
        mvc.perform(get("/api/v1/notifications/7").header("X-User-Id", "8")).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/notifications/7")).andExpect(status().isUnauthorized());
        verify(repository, times(1)).findByCustomerIdOrderByTimestampDescIdDesc(any());
    }

    @Test
    void kafkaEventsAreStoredAsNotifications() {
        when(repository.save(any(Notification.class))).thenAnswer(i -> i.getArgument(0));
        new NotificationKafkaListener(service).handleNotificationEvent(new NotificationEvent(7L, "PAYMENT_PAID", "Payment done"));

        ArgumentCaptor<Notification> saved = ArgumentCaptor.forClass(Notification.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getCustomerId()).isEqualTo(7L);
        assertThat(saved.getValue().getMessage()).isEqualTo("Payment done");
        assertThat(saved.getValue().getTimestamp()).isNotNull();
        assertThat(saved.getValue().getId()).isNull();
    }
}
