package com.example.notificationservice;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {

    @Mock
    private NotificationRepository repository;

    private static Notification notification(long id, long customerId, String message, LocalDateTime at) {
        Notification n = new Notification();
        n.setId(id);
        n.setCustomerId(customerId);
        n.setMessage(message);
        n.setTimestamp(at);
        return n;
    }

    @Test
    void returnsOnlyTheCustomersNotificationsNewestFirst() throws Exception {
        LocalDateTime t = LocalDateTime.of(2026, 11, 30, 10, 0);
        when(repository.findAll()).thenReturn(List.of(
                notification(1, 7, "older", t),
                notification(2, 8, "someone else", t.plusHours(2)),
                notification(3, 7, "newer", t.plusHours(1))));
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new NotificationController(repository)).build();

        mvc.perform(get("/api/v1/notifications/7").header("X-User-Id", "7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].message").value("newer"))
                .andExpect(jsonPath("$[1].message").value("older"));
    }

    @Test
    void onlyTheCustomerCanReadTheirNotifications() throws Exception {
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new NotificationController(repository)).build();
        mvc.perform(get("/api/v1/notifications/7").header("X-User-Id", "8")).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/notifications/7")).andExpect(status().isUnauthorized());
        org.mockito.Mockito.verifyNoInteractions(repository);
    }

    @Test
    void kafkaEventsAreStoredAsNotifications() {
        new NotificationKafkaListener(repository)
                .handleNotificationEvent(new NotificationEvent(7L, "PAYMENT_CREATED", "Payment done"));

        ArgumentCaptor<Notification> saved = ArgumentCaptor.forClass(Notification.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getCustomerId()).isEqualTo(7L);
        assertThat(saved.getValue().getMessage()).isEqualTo("Payment done");
        assertThat(saved.getValue().getTimestamp()).isNotNull();
        assertThat(saved.getValue().getId()).isNull();
    }
}
