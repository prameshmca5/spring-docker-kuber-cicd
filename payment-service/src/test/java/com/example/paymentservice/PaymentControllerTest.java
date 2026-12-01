package com.example.paymentservice;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class PaymentControllerTest {

    @Mock
    private PaymentRepository repository;

    @Mock
    private KafkaTemplate<String, NotificationEvent> kafkaTemplate;

    private MockMvc mvc;

    private static Payment payment(Long id) {
        Payment p = new Payment();
        p.setId(id);
        p.setAccountId(42L);
        p.setAmount(125.5);
        p.setStatus("COMPLETED");
        return p;
    }

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new PaymentController(repository, kafkaTemplate)).build();
    }

    @Test
    void listsPayments() throws Exception {
        when(repository.findAll()).thenReturn(List.of(payment(1L), payment(2L)));

        mvc.perform(get("/api/v1/payments"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].status").value("COMPLETED"));
    }

    @Test
    void getsAPaymentById() throws Exception {
        when(repository.findById(1L)).thenReturn(Optional.of(payment(1L)));

        mvc.perform(get("/api/v1/payments/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountId").value(42))
                .andExpect(jsonPath("$.amount").value(125.5));
    }

    @Test
    void unknownPaymentIs404() throws Exception {
        when(repository.findById(9L)).thenReturn(Optional.empty());
        mvc.perform(get("/api/v1/payments/9")).andExpect(status().isNotFound());
    }

    @Test
    void createSavesOnlyClientFieldsAndPublishesAnEvent() throws Exception {
        when(repository.save(any(Payment.class))).thenAnswer(inv -> {
            Payment p = inv.getArgument(0);
            p.setId(7L);
            return p;
        });

        // An "id" in the body must be ignored: the database generates it.
        mvc.perform(post("/api/v1/payments").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":1,\"accountId\":42,\"amount\":125.5,\"status\":\"PENDING\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.status").value("PENDING"));

        ArgumentCaptor<Payment> saved = ArgumentCaptor.forClass(Payment.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getAccountId()).isEqualTo(42L);

        ArgumentCaptor<NotificationEvent> event = ArgumentCaptor.forClass(NotificationEvent.class);
        verify(kafkaTemplate).send(eq("payment.created"), eq("7"), event.capture());
        assertThat(event.getValue().customerId()).isEqualTo(42L);
        assertThat(event.getValue().eventType()).isEqualTo("PAYMENT_CREATED");
        assertThat(event.getValue().message()).isEqualTo("Payment of amount 125.50 processed successfully");
    }

    @Test
    void createRequestIgnoresAnId() {
        Payment p = new CreatePaymentRequest(42L, 10.0, "PENDING").toEntity();
        assertThat(p.getId()).isNull();
        assertThat(p.getAmount()).isEqualTo(10.0);
    }

    @Test
    void deletesAnExistingPayment() throws Exception {
        when(repository.existsById(1L)).thenReturn(true);

        mvc.perform(delete("/api/v1/payments/1")).andExpect(status().isNoContent());
        verify(repository).deleteById(1L);
    }

    @Test
    void deletingAnUnknownPaymentIs404() throws Exception {
        when(repository.existsById(9L)).thenReturn(false);

        mvc.perform(delete("/api/v1/payments/9")).andExpect(status().isNotFound());
        verify(repository, never()).deleteById(any());
    }
}
