package com.example.transactionservice;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class TransactionControllerTest {

    @Mock private TransactionRepository repository;
    @Mock private AccountClient accounts;
    private MockMvc mvc;

    private static final LocalDateTime T0 = LocalDateTime.of(2026, 12, 1, 9, 0);
    private static final String BODY = "{\"accountId\":1,\"amount\":25.5,\"type\":\"CREDIT\",\"description\":\"Salary\"}";

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new TransactionController(repository, accounts)).build();
    }

    private void owns(long userId, Long... accountIds) {
        when(accounts.accountsOf(userId)).thenReturn(java.util.Arrays.stream(accountIds).map(AccountClient.AccountRef::new).toList());
    }

    private static BankTransaction tx(long id, long accountId, LocalDateTime at) {
        BankTransaction t = new BankTransaction();
        t.setId(id);
        t.setAccountId(accountId);
        t.setAmount(10.0);
        t.setType("DEBIT");
        t.setDescription("tx " + id);
        t.setTimestamp(at);
        return t;
    }

    @Test
    void listsTheCallersAccountsNewestFirst() throws Exception {
        owns(7, 1L, 2L);
        when(repository.findByAccountIdIn(Set.of(1L, 2L))).thenReturn(List.of(
                tx(1, 1, T0), tx(2, 2, T0.plusHours(1)), tx(3, 1, T0)));

        mvc.perform(get("/api/v1/transactions").header("X-User-Id", "7").param("accountId", "1,2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[0].id").value(2))
                .andExpect(jsonPath("$[1].id").value(3))   // same time: higher id first
                .andExpect(jsonPath("$[2].id").value(1))
                .andExpect(jsonPath("$[0].description").value("tx 2"));
    }

    @Test
    void withoutAFilterListsAllOfTheCallersAccounts() throws Exception {
        owns(7, 1L);
        when(repository.findByAccountIdIn(Set.of(1L))).thenReturn(List.of(tx(1, 1, T0)));
        mvc.perform(get("/api/v1/transactions").header("X-User-Id", "7")).andExpect(jsonPath("$", hasSize(1)));
        verify(repository, never()).findAll();
    }

    @Test
    void aCustomerWithoutAccountsGetsAnEmptyList() throws Exception {
        owns(7);
        mvc.perform(get("/api/v1/transactions").header("X-User-Id", "7")).andExpect(jsonPath("$", hasSize(0)));
        verifyNoInteractions(repository);
    }

    @Test
    void anotherCustomersAccountIsForbidden() throws Exception {
        owns(7, 1L);
        mvc.perform(get("/api/v1/transactions").header("X-User-Id", "7").param("accountId", "1,99"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("You can only see your own accounts"));
        verifyNoInteractions(repository);
    }

    @Test
    void getsOneOfTheCallersTransactionsOr404() throws Exception {
        owns(7, 1L);
        when(repository.findById(1L)).thenReturn(Optional.of(tx(1, 1, T0)));
        when(repository.findById(2L)).thenReturn(Optional.of(tx(2, 99, T0)));   // someone else's
        when(repository.findById(9L)).thenReturn(Optional.empty());
        mvc.perform(get("/api/v1/transactions/1").header("X-User-Id", "7")).andExpect(jsonPath("$.type").value("DEBIT"));
        mvc.perform(get("/api/v1/transactions/2").header("X-User-Id", "7")).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/transactions/9").header("X-User-Id", "7")).andExpect(status().isNotFound());
    }

    @Test
    void readsWithoutTheGatewayIdentityAreRejected() throws Exception {
        mvc.perform(get("/api/v1/transactions"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Sign in required"));
    }

    @Test
    void recordsATransactionForAnInternalCaller() throws Exception {
        when(repository.save(any(BankTransaction.class))).thenAnswer(inv -> inv.getArgument(0));

        mvc.perform(post("/api/v1/transactions").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.description").value("Salary"));

        ArgumentCaptor<BankTransaction> saved = ArgumentCaptor.forClass(BankTransaction.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getAmount()).isEqualTo(25.5);
        assertThat(saved.getValue().getType()).isEqualTo("CREDIT");
        assertThat(saved.getValue().getTimestamp()).isNotNull();
    }

    @Test
    void customersCannotRecordTransactionsThroughTheGateway() throws Exception {
        mvc.perform(post("/api/v1/transactions").header("X-User-Id", "7").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Transactions are recorded by account-service only"));
        verifyNoInteractions(repository);
    }

    @Test
    void validatesTheBody() throws Exception {
        mvc.perform(post("/api/v1/transactions").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":-1,\"type\":\"REFUND\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("accountId is required; amount must be greater than 0; type must be CREDIT or DEBIT"));
        verifyNoInteractions(repository);
    }
}
