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
        mvc.perform(get("/api/v1/accounts").param("customerId", "7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].accountNumber").value("CB0000000001"));
    }

    @Test
    void getsOneAccountOr404() throws Exception {
        when(service.get(1L)).thenReturn(account());
        when(service.get(9L)).thenThrow(new AccountNotFoundException("Account 9 not found"));
        mvc.perform(get("/api/v1/accounts/1")).andExpect(jsonPath("$.balance").value(250.0));
        mvc.perform(get("/api/v1/accounts/9"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Account 9 not found"));
    }

    @Test
    void opensAnAccount() throws Exception {
        when(service.open(any())).thenReturn(account());
        mvc.perform(post("/api/v1/accounts").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":7,\"accountType\":\"SAVINGS\",\"initialDeposit\":250}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1));
    }

    @Test
    void rejectsAnInvalidAccountRequest() throws Exception {
        mvc.perform(post("/api/v1/accounts").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accountType\":\"GOLD\",\"initialDeposit\":-1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(
                        "accountType must be SAVINGS, CURRENT or SALARY; customerId is required; initialDeposit must not be negative"));
        verifyNoInteractions(service);
    }

    @Test
    void transfersAndReportsProblemsAs400() throws Exception {
        when(service.transfer(any())).thenReturn(account())
                .thenThrow(new TransferException("Insufficient funds: available 250.00"));
        String body = "{\"fromAccountId\":1,\"toAccountNumber\":\"CB2\",\"amount\":10}";

        mvc.perform(post("/api/v1/accounts/transfer").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/accounts/transfer").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Insufficient funds: available 250.00"));
    }
}
