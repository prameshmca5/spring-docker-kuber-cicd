package com.example.paymentservice;

import com.example.paymentservice.api.PaymentController;
import com.example.paymentservice.application.PaymentExecutor;
import com.example.paymentservice.application.PaymentService;
import com.example.paymentservice.domain.Payment;
import com.example.paymentservice.infrastructure.ClockConfig;
import com.example.paymentservice.infrastructure.accounts.AccountClient;
import com.example.paymentservice.infrastructure.messaging.Events;
import com.example.paymentservice.infrastructure.messaging.NotificationEvent;
import com.example.paymentservice.infrastructure.persistence.PaymentRepository;
import com.example.platform.idempotency.Idempotency;
import com.example.platform.outbox.Outbox;
import com.example.platform.security.Caller;
import com.example.platform.security.CallerArgumentResolver;
import com.example.platform.web.BankingException;
import com.example.platform.web.PlatformExceptionHandler;
import feign.FeignException;
import feign.Request;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PaymentsTest {
    private final PaymentRepository repo = mock(PaymentRepository.class);
    private final AccountClient accounts = mock(AccountClient.class);
    private final Outbox outbox = mock(Outbox.class);
    private final Events events = new Events(outbox);
    private final PaymentService service = new PaymentService(repo, accounts, events);
    private final Caller alice = new Caller(7L, "ROLE_USER");
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-10T06:00:00Z"), ZoneOffset.UTC);
    private final LocalDate today = LocalDate.of(2026, 12, 10);
    private PaymentExecutor executor;

    @BeforeEach
    void setUp() {
        when(accounts.accountsOf(7L)).thenReturn(List.of(new AccountClient.AccountRef(42L, "CB42")));
        when(repo.save(any(Payment.class))).thenAnswer(i -> i.getArgument(0));
        PlatformTransactionManager tm = mock(PlatformTransactionManager.class);
        when(tm.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        executor = new PaymentExecutor(repo, accounts, events, tm, clock);
    }

    private static Payment payment(long id, Long customer, long account, String amount, LocalDate due) {
        Payment p = new Payment(customer, account, "electricity", "Electricity", new BigDecimal(amount), due);
        ReflectionTestUtils.setField(p, "id", id);
        return p;
    }

    private static FeignException feign(int status, String body) {
        Request req = Request.create(Request.HttpMethod.POST, "/internal/accounts/42/debit", Map.of(), null, StandardCharsets.UTF_8, null);
        return FeignException.errorStatus("debit", feign.Response.builder().status(status).reason("x").request(req)
                .body(body, StandardCharsets.UTF_8).headers(Map.of()).build());
    }

    @Test
    void lifecycle() {
        Payment p = payment(1, 7L, 42, "100", today);
        assertThat(p.isDue(today)).isTrue();
        assertThat(p.isDue(today.minusDays(1))).isFalse();
        p.markPaid(LocalDateTime.now());
        assertThat(p.getStatus()).isEqualTo(Payment.PAID);
        assertThat(p.getPaidAt()).isNotNull();
        assertThatThrownBy(p::cancel).isInstanceOf(BankingException.Conflict.class);
        assertThatThrownBy(() -> p.markFailed("x")).isInstanceOf(IllegalStateException.class);
        Payment q = payment(2, null, 42, "5", null);
        assertThat(q.isDue(today)).isTrue();
        q.assignCustomer(8L);
        q.assignCustomer(9L);
        assertThat(q.getCustomerId()).isEqualTo(8L);
        q.markFailed("x".repeat(300));
        assertThat(q.getFailureReason()).hasSize(200);
        Payment r = new Payment(7L, 42L, null, null, BigDecimal.ONE, today);
        assertThat(r.label()).isEqualTo("Bill payment");
        r.cancel();
        assertThat(r.getStatus()).isEqualTo(Payment.CANCELLED);
        assertThat(r.getBillerId()).isNull();
        assertThat(p.getBillerName()).isEqualTo("Electricity");
        assertThat(p.getCreatedAt()).isNotNull();
        assertThat(p.getAccountId()).isEqualTo(42L);
        assertThat(p.getDueDate()).isEqualTo(today);
        assertThat(new ClockConfig()).isNotNull();
    }

    @Test
    void schedulingIsForOwnAccountsOnly() {
        Payment p = service.schedule(alice, 42L, "mobile", "Mobile Recharge", new BigDecimal("399"), null);
        assertThat(p.getStatus()).isEqualTo(Payment.SCHEDULED);
        assertThat(p.getCustomerId()).isEqualTo(7L);
        assertThat(p.getDueDate()).isEqualTo(LocalDate.now());
        verify(outbox).publish(eq(Events.PAYMENT_CREATED), eq("7"), argThat(e -> ((NotificationEvent) e).eventType().equals("PAYMENT_SCHEDULED")));
        assertThatThrownBy(() -> service.schedule(alice, 99L, null, null, BigDecimal.ONE, null)).isInstanceOf(BankingException.NotFound.class);
        assertThatThrownBy(() -> service.schedule(alice, 42L, null, null, BigDecimal.ONE, LocalDate.now().minusDays(1)))
                .isInstanceOf(BankingException.RuleViolation.class);
    }

    @Test
    void listGetCancel() {
        Payment mine = payment(1, 7L, 42, "100", today);
        Payment legacy = payment(2, null, 42, "50", null);
        Payment theirs = payment(3, 8L, 77, "5", today);
        when(repo.mine(eq(7L), any())).thenReturn(List.of(mine, legacy));
        when(repo.findById(1L)).thenReturn(Optional.of(mine));
        when(repo.findById(2L)).thenReturn(Optional.of(legacy));
        when(repo.findById(3L)).thenReturn(Optional.of(theirs));
        assertThat(service.list(alice)).hasSize(2);
        assertThat(service.get(alice, 2L)).isSameAs(legacy);
        assertThatThrownBy(() -> service.get(alice, 3L)).isInstanceOf(BankingException.NotFound.class);
        assertThat(service.cancel(alice, 1L).getStatus()).isEqualTo(Payment.CANCELLED);
        when(accounts.accountsOf(7L)).thenReturn(List.of());
        service.list(alice);
        verify(repo).mine(7L, Set.of(-1L));
    }

    @Test
    void executorPaysFailsOrRetries() {
        Payment ok = payment(1, 7L, 42, "100", today);
        Payment poor = payment(2, 7L, 42, "99999", today);
        Payment down = payment(3, 7L, 42, "5", today);
        Payment legacy = payment(4, null, 42, "10", null);
        Payment orphan = payment(5, null, 77, "10", null);
        when(repo.due(eq(today), any())).thenReturn(List.of(ok, poor, down, legacy, orphan));
        for (Payment p : List.of(ok, poor, down, legacy, orphan)) when(repo.findById(p.getId())).thenReturn(Optional.of(p));
        when(accounts.balances()).thenReturn(List.of(new AccountClient.Balance(42L, "CB42", 7L, BigDecimal.TEN)));
        when(accounts.debit(eq(42L), argThat(r -> r != null && r.reference().equals("payment-2"))))
                .thenThrow(feign(422, "{\"status\":422,\"message\":\"Insufficient funds\"}"));
        when(accounts.debit(eq(42L), argThat(r -> r != null && r.reference().equals("payment-3"))))
                .thenThrow(new RuntimeException("circuit open", feign(503, "")));

        PaymentExecutor.Run run = executor.executeDue();

        assertThat(run).isEqualTo(new PaymentExecutor.Run(2, 2, 1));
        assertThat(ok.getStatus()).isEqualTo(Payment.PAID);
        assertThat(poor.getStatus()).isEqualTo(Payment.FAILED);
        assertThat(poor.getFailureReason()).isEqualTo("Insufficient funds");
        assertThat(down.getStatus()).isEqualTo(Payment.SCHEDULED);
        assertThat(legacy.getStatus()).isEqualTo(Payment.PAID);
        assertThat(legacy.getCustomerId()).isEqualTo(7L);
        assertThat(orphan.getStatus()).isEqualTo(Payment.FAILED);
        verify(accounts).debit(42L, new AccountClient.DebitRequest("payment-1", 7L, new BigDecimal("100"), "Bill payment: Electricity"));
        verify(outbox, times(3)).publish(eq(Events.PAYMENT_CREATED), eq("7"), any());

        when(repo.due(eq(today), any())).thenReturn(List.of());
        assertThat(executor.executeDue()).isEqualTo(new PaymentExecutor.Run(0, 0, 0));
    }

    @Test
    void feignErrorsAreReadable() {
        assertThat(PaymentExecutor.messageOf(feign(404, "{\"message\":\"Account 42 not found\"}"))).isEqualTo("Account 42 not found");
        assertThat(PaymentExecutor.messageOf(feign(409, "nope"))).isEqualTo("Declined by the bank (HTTP 409)");
        assertThat(PaymentExecutor.feignCause(new RuntimeException("x"))).isNull();
    }

    @Test
    @SuppressWarnings("unchecked")
    void api() throws Exception {
        Idempotency idem = mock(Idempotency.class);
        when(idem.execute(anyString(), any(), any(), any())).thenAnswer(i -> ((Supplier<ResponseEntity<?>>) i.getArgument(3)).get());
        PaymentService svc = mock(PaymentService.class);
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new PaymentController(svc, idem)).setControllerAdvice(new PlatformExceptionHandler())
                .setCustomArgumentResolvers(new CallerArgumentResolver()).build();
        Payment p = payment(9, 7L, 42, "399", today);
        when(svc.list(any())).thenReturn(List.of(p));
        when(svc.get(any(), eq(9L))).thenReturn(p);
        when(svc.schedule(any(), eq(42L), eq("mobile"), eq("Mobile Recharge"), any(), eq(today))).thenReturn(p);
        when(svc.cancel(any(), eq(9L))).thenReturn(p);

        mvc.perform(get("/api/v1/payments").header("X-User-Id", "7")).andExpect(jsonPath("$[0].status").value("SCHEDULED"));
        mvc.perform(get("/api/v1/payments/9").header("X-User-Id", "7")).andExpect(jsonPath("$.billerName").value("Electricity"));
        mvc.perform(post("/api/v1/payments").header("X-User-Id", "7").header("Idempotency-Key", "p1").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accountId\":42,\"amount\":399,\"billerId\":\"mobile\",\"billerName\":\"Mobile Recharge\",\"dueDate\":\"2026-12-10\",\"status\":\"PAID\"}"))
                .andExpect(status().isCreated());
        verify(idem).execute(eq("payment:7"), eq("p1"), any(), any());
        mvc.perform(post("/api/v1/payments").header("X-User-Id", "7").contentType(MediaType.APPLICATION_JSON).content("{\"amount\":0}"))
                .andExpect(status().isBadRequest());
        mvc.perform(delete("/api/v1/payments/9").header("X-User-Id", "7")).andExpect(status().isOk());
        mvc.perform(get("/api/v1/payments")).andExpect(status().isUnauthorized());
    }
}
