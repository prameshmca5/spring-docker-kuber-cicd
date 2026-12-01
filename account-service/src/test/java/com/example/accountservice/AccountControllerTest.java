package com.example.accountservice;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class AccountControllerTest {

    @Mock private AccountService service;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new AccountController(service))
                .setControllerAdvice(new ApiExceptionHandler()).build();
    }

    private static Account account() {
        Account a = new Account();
        a.setId(1L);
        a.setCustomerId(7L);
        a.setBalance(250.0);
        a.setAccountType("SAVINGS");
        a.setAccountNumber("CB0000000001");
        return a;
    }

    @Test
    void listsACustomersAccounts() throws Exception {
        when(service.list(7L)).thenReturn(List.of(account()));
        mvc.perform(get("/api/v1/accounts").header("X-User-Id", "7"))
                .andExpect(jsonPath("$", hasSize(1)));
        mvc.perform(get("/api/v1/accounts").header("X-User-Id", "7").param("customerId", "7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].accountNumber").value("CB0000000001"));
    }

    @Test
    void getsOneAccountOr404() throws Exception {
        when(service.get(1L, 7L)).thenReturn(account());
        when(service.get(9L, 7L)).thenThrow(new AccountNotFoundException("Account 9 not found"));
        mvc.perform(get("/api/v1/accounts/1").header("X-User-Id", "7")).andExpect(jsonPath("$.balance").value(250.0));
        mvc.perform(get("/api/v1/accounts/9").header("X-User-Id", "7"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Account 9 not found"));
    }

    @Test
    void opensAnAccount() throws Exception {
        when(service.open(eq(7L), any())).thenReturn(account());
        // A customerId in the body is ignored: the owner is always the caller.
        mvc.perform(post("/api/v1/accounts").header("X-User-Id", "7").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":99,\"accountType\":\"SAVINGS\",\"initialDeposit\":250}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1));
        verify(service).open(7L, new OpenAccountRequest("SAVINGS", 250.0));
    }

    @Test
    void rejectsAnInvalidAccountRequest() throws Exception {
        mvc.perform(post("/api/v1/accounts").header("X-User-Id", "7").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accountType\":\"GOLD\",\"initialDeposit\":-1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(
                        "accountType must be SAVINGS, CURRENT or SALARY; initialDeposit must not be negative"));
        verifyNoInteractions(service);
    }

    @Test
    void transfersAndReportsProblemsAs400() throws Exception {
        when(service.transfer(eq(7L), any())).thenReturn(account())
                .thenThrow(new TransferException("Insufficient funds: available 250.00"));
        String body = "{\"fromAccountId\":1,\"toAccountNumber\":\"CB2\",\"amount\":10}";

        mvc.perform(post("/api/v1/accounts/transfer").header("X-User-Id", "7").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/accounts/transfer").header("X-User-Id", "7").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Insufficient funds: available 250.00"));
    }

    @Test
    void anotherCustomersListIsForbidden() throws Exception {
        mvc.perform(get("/api/v1/accounts").header("X-User-Id", "7").param("customerId", "8"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("You can only see your own accounts"));
        verifyNoInteractions(service);
    }

    @Test
    void requestsWithoutTheGatewayIdentityAreRejected() throws Exception {
        mvc.perform(get("/api/v1/accounts"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Sign in required"));
        mvc.perform(post("/api/v1/accounts/transfer").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fromAccountId\":1,\"toAccountNumber\":\"CB2\",\"amount\":10}"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }
}
