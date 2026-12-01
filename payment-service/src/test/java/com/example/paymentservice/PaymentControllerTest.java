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

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;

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

    @Mock private PaymentRepository repository;
    @Mock private KafkaTemplate<String, NotificationEvent> kafkaTemplate;
    @Mock private AccountClient accounts;
    private MockMvc mvc;

    private static Payment payment(Long id, Long accountId) {
        Payment p = new Payment();
        p.setId(id);
        p.setAccountId(accountId);
        p.setAmount(125.5);
        p.setStatus("SCHEDULED");
        return p;
    }

    private void owns(Long... ids) {
        when(accounts.accountsOf(7L)).thenReturn(Arrays.stream(ids).map(AccountClient.AccountRef::new).toList());
    }

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new PaymentController(repository, kafkaTemplate, accounts)).build();
    }

    @Test
    void listsOnlyPaymentsOfTheCallersAccounts() throws Exception {
        owns(42L, 43L);
        when(repository.findByAccountIdIn(Set.of(42L, 43L))).thenReturn(List.of(payment(1L, 42L)));
        mvc.perform(get("/api/v1/payments").header("X-User-Id", "7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].status").value("SCHEDULED"));
        verify(repository, never()).findAll();
    }

    @Test
    void aCustomerWithoutAccountsHasNoPayments() throws Exception {
        owns();
        mvc.perform(get("/api/v1/payments").header("X-User-Id", "7")).andExpect(jsonPath("$", hasSize(0)));
        verifyNoInteractions(repository);
    }

    @Test
    void getsOwnPaymentButNotSomeoneElses() throws Exception {
        owns(42L);
        when(repository.findById(1L)).thenReturn(Optional.of(payment(1L, 42L)));
        when(repository.findById(2L)).thenReturn(Optional.of(payment(2L, 99L)));
        when(repository.findById(9L)).thenReturn(Optional.empty());
        mvc.perform(get("/api/v1/payments/1").header("X-User-Id", "7")).andExpect(jsonPath("$.amount").value(125.5));
        mvc.perform(get("/api/v1/payments/2").header("X-User-Id", "7")).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/payments/9").header("X-User-Id", "7")).andExpect(status().isNotFound());
    }

    @Test
    void createsForAnOwnAccountAndNotifiesTheCustomer() throws Exception {
        owns(42L);
        when(repository.save(any(Payment.class))).thenAnswer(inv -> {
            Payment p = inv.getArgument(0);
            p.setId(7L);
            return p;
        });

        // An "id" in the body must be ignored: the database generates it.
        mvc.perform(post("/api/v1/payments").header("X-User-Id", "7").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":1,\"accountId\":42,\"amount\":125.5,\"status\":\"SCHEDULED\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(7));

        ArgumentCaptor<NotificationEvent> event = ArgumentCaptor.forClass(NotificationEvent.class);
        verify(kafkaTemplate).send(eq("payment.created"), eq("7"), event.capture());
        assertThat(event.getValue().customerId()).isEqualTo(7L);    // the customer, not the account id
        assertThat(event.getValue().eventType()).isEqualTo("PAYMENT_CREATED");
        assertThat(event.getValue().message()).isEqualTo("Payment of amount 125.50 processed successfully");
    }

    @Test
    void cannotPayFromSomeoneElsesAccount() throws Exception {
        owns(42L);
        mvc.perform(post("/api/v1/payments").header("X-User-Id", "7").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accountId\":99,\"amount\":10}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Account 99 not found"));
        mvc.perform(post("/api/v1/payments").header("X-User-Id", "7").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":10}"))
                .andExpect(status().isNotFound());
        verify(repository, never()).save(any());
        verifyNoInteractions(kafkaTemplate);
    }

    @Test
    void createRequestIgnoresAnId() {
        Payment p = new CreatePaymentRequest(42L, 10.0, "PENDING").toEntity();
        assertThat(p.getId()).isNull();
        assertThat(p.getAmount()).isEqualTo(10.0);
    }

    @Test
    void deletesOnlyOwnPayments() throws Exception {
        owns(42L);
        when(repository.findById(1L)).thenReturn(Optional.of(payment(1L, 42L)));
        when(repository.findById(2L)).thenReturn(Optional.of(payment(2L, 99L)));

        mvc.perform(delete("/api/v1/payments/1").header("X-User-Id", "7")).andExpect(status().isNoContent());
        mvc.perform(delete("/api/v1/payments/2").header("X-User-Id", "7")).andExpect(status().isNotFound());
        verify(repository).deleteById(1L);
        verify(repository, never()).deleteById(2L);
    }

    @Test
    void requestsWithoutTheGatewayIdentityAreRejected() throws Exception {
        mvc.perform(get("/api/v1/payments"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Sign in required"));
        verifyNoInteractions(repository, accounts);
    }
}
