package com.example.accountservice.api;

import com.example.accountservice.application.AccountService;
import com.example.accountservice.application.MoneyMovement;
import com.example.accountservice.application.PaymentDebitService;
import com.example.accountservice.application.TransferService;
import com.example.accountservice.domain.Account;
import com.example.accountservice.domain.AccountType;
import com.example.accountservice.domain.Movement;
import com.example.accountservice.infrastructure.persistence.AccountRepository;
import com.example.platform.idempotency.Idempotency;
import com.example.platform.security.Caller;
import com.example.platform.security.CallerArgumentResolver;
import com.example.platform.web.BankingException;
import com.example.platform.web.PlatformExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.util.List;
import java.util.function.Supplier;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ApiTest {
    private final AccountService accounts = mock(AccountService.class);
    private final TransferService transfers = mock(TransferService.class);
    private final Idempotency idempotency = mock(Idempotency.class);
    private final PaymentDebitService debits = mock(PaymentDebitService.class);
    private final AccountRepository repo = mock(AccountRepository.class);
    private MockMvc mvc;
    private Account acc;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new AccountController(accounts, transfers, idempotency), new InternalAccountController(debits, repo))
                .setControllerAdvice(new PlatformExceptionHandler()).setCustomArgumentResolvers(new CallerArgumentResolver()).build();
        when(idempotency.execute(anyString(), any(), any(), any())).thenAnswer(i -> ((Supplier<ResponseEntity<?>>) i.getArgument(3)).get());
        acc = new Account(7L, AccountType.SAVINGS, "CB0000000001");
        ReflectionTestUtils.setField(acc, "id", 1L);
        acc.credit(new BigDecimal("250"));
    }

    @Test
    void listsAndGetsTheCallersAccounts() throws Exception {
        when(accounts.list(any(Caller.class))).thenReturn(List.of(acc));
        when(accounts.get(eq(1L), any())).thenReturn(acc);
        mvc.perform(get("/api/v1/accounts").header("X-User-Id", "7")).andExpect(jsonPath("$[0].accountNumber").value("CB0000000001"));
        mvc.perform(get("/api/v1/accounts").header("X-User-Id", "7").param("customerId", "7")).andExpect(status().isOk());
        mvc.perform(get("/api/v1/accounts").header("X-User-Id", "7").param("customerId", "8")).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("You can only see your own accounts"));
        mvc.perform(get("/api/v1/accounts/1").header("X-User-Id", "7")).andExpect(jsonPath("$.balance").value(250.0));
        mvc.perform(get("/api/v1/accounts")).andExpect(status().isUnauthorized());
    }

    @Test
    void opensWithTheIdempotencyKeyScopedToTheCaller() throws Exception {
        when(accounts.open(any(), eq(AccountType.SAVINGS), any())).thenReturn(acc);
        mvc.perform(post("/api/v1/accounts").header("X-User-Id", "7").header("Idempotency-Key", "k1")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"customerId\":99,\"accountType\":\"SAVINGS\",\"initialDeposit\":250}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(1));
        verify(idempotency).execute(eq("open:7"), eq("k1"), any(), any());
        verify(accounts).open(argThat(c -> c.id() == 7L), eq(AccountType.SAVINGS), argThat(d -> d.compareTo(new BigDecimal("250")) == 0));
        mvc.perform(post("/api/v1/accounts").header("X-User-Id", "7").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accountType\":\"GOLD\",\"initialDeposit\":-1}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.details", hasSize(2)));
    }

    @Test
    void transfersReturnTheSourceAccountOrTheReasons() throws Exception {
        Movement m = new Movement("TRF-1", Movement.Kind.TRANSFER, Movement.Status.COMPLETED, 7L, acc, null, "CB2", BigDecimal.TEN, null, null);
        when(transfers.transfer(any(), eq(1L), eq("CB2"), any(), any())).thenReturn(new MoneyMovement.Outcome(m, acc))
                .thenThrow(new BankingException.RuleViolation("Transfer blocked", List.of("Daily limit of ₹2,00,000 would be exceeded")));
        String body = "{\"fromAccountId\":1,\"toAccountNumber\":\"CB2\",\"amount\":10}";
        mvc.perform(post("/api/v1/accounts/transfer").header("X-User-Id", "7").header("Idempotency-Key", "t1")
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isOk()).andExpect(jsonPath("$.accountNumber").value("CB0000000001"));
        verify(idempotency).execute(eq("transfer:7"), eq("t1"), any(), any());
        mvc.perform(post("/api/v1/accounts/transfer").header("X-User-Id", "7").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.message").value("Transfer blocked"))
                .andExpect(jsonPath("$.details[0]").value("Daily limit of ₹2,00,000 would be exceeded"));
        mvc.perform(post("/api/v1/accounts/transfer").header("X-User-Id", "7").contentType(MediaType.APPLICATION_JSON)
                .content("{\"fromAccountId\":1,\"toAccountNumber\":\"CB2\",\"amount\":1.001}")).andExpect(status().isBadRequest());
    }

    @Test
    void historyShowsBlockedAttemptsWithReasons() throws Exception {
        Movement blocked = new Movement("TRF-2", Movement.Kind.TRANSFER, Movement.Status.BLOCKED, 7L, acc, null, "CB2",
                new BigDecimal("60000"), "Car", List.of("A first transfer to a new payee is limited to ₹50,000"));
        when(accounts.history(any(), eq(20))).thenReturn(List.of(blocked));
        mvc.perform(get("/api/v1/accounts/transfers").header("X-User-Id", "7").param("limit", "20"))
                .andExpect(jsonPath("$[0].status").value("BLOCKED"))
                .andExpect(jsonPath("$[0].kind").value("TRANSFER"))
                .andExpect(jsonPath("$[0].fromAccountNumber").value("CB0000000001"))
                .andExpect(jsonPath("$[0].toAccountNumber").value("CB2"))
                .andExpect(jsonPath("$[0].reasons[0]").value("A first transfer to a new payee is limited to ₹50,000"));
    }

    @Test
    void internalDebitAndBalances() throws Exception {
        Movement paid = new Movement("payment-9", Movement.Kind.BILL_PAYMENT, Movement.Status.COMPLETED, 7L, acc, null, "Electricity",
                new BigDecimal("1200"), "Electricity", null);
        when(debits.debit(7L, 1L, "payment-9", new BigDecimal("1200"), "Electricity")).thenReturn(paid);
        mvc.perform(post("/internal/accounts/1/debit").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reference\":\"payment-9\",\"customerId\":7,\"amount\":1200,\"description\":\"Electricity\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("COMPLETED")).andExpect(jsonPath("$.reference").value("payment-9"));
        Movement refund = new Movement("refund-payment-9", Movement.Kind.REFUND, Movement.Status.COMPLETED, 7L, null, acc, null,
                new BigDecimal("1200"), "Refund", null);
        when(debits.refund(7L, 1L, "refund-payment-9", "payment-9", new BigDecimal("1200"), "Refund")).thenReturn(refund);
        mvc.perform(post("/internal/accounts/1/refund").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reference\":\"refund-payment-9\",\"originalReference\":\"payment-9\",\"customerId\":7,\"amount\":1200,\"description\":\"Refund\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.reference").value("refund-payment-9"));
        when(repo.findAll()).thenReturn(List.of(acc));
        mvc.perform(get("/internal/accounts/balances")).andExpect(jsonPath("$[0].balance").value(250.0))
                .andExpect(jsonPath("$[0].customerId").value(7));
    }
}
