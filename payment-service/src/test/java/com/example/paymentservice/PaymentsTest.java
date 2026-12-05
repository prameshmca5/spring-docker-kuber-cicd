package com.example.paymentservice;

import com.example.paymentservice.api.PaymentController;
import com.example.paymentservice.application.PaymentSaga;
import com.example.paymentservice.application.PaymentService;
import com.example.paymentservice.domain.Payment;
import com.example.paymentservice.domain.SagaStep;
import com.example.paymentservice.infrastructure.ClockConfig;
import com.example.paymentservice.infrastructure.accounts.AccountClient;
import com.example.paymentservice.infrastructure.billers.BillerGateway;
import com.example.paymentservice.infrastructure.billers.SimulatedBillerGateway;
import com.example.paymentservice.infrastructure.messaging.Events;
import com.example.paymentservice.infrastructure.messaging.NotificationEvent;
import com.example.paymentservice.infrastructure.persistence.PaymentRepository;
import com.example.paymentservice.infrastructure.persistence.SagaStepRepository;
import com.example.platform.idempotency.Idempotency;
import com.example.platform.outbox.Outbox;
import com.example.platform.security.Caller;
import com.example.platform.security.CallerArgumentResolver;
import com.example.platform.metrics.BankingMetrics;
import com.example.platform.web.BankingException;
import io.micrometer.core.instrument.Counter;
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
    private final SagaStepRepository stepsRepo = mock(SagaStepRepository.class);
    private final AccountClient accounts = mock(AccountClient.class);
    private final BillerGateway billers = mock(BillerGateway.class);
    private final Outbox outbox = mock(Outbox.class);
    private final Events events = new Events(outbox);
    private final BankingMetrics metrics = mock(BankingMetrics.class);
    private final PaymentService service = new PaymentService(repo, stepsRepo, accounts, events, metrics);
    private final Caller alice = new Caller(7L, "ROLE_USER");
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-10T06:00:00Z"), ZoneOffset.UTC);
    private final LocalDate today = LocalDate.of(2026, 12, 10);
    private final List<SagaStep> log = new ArrayList<>();
    private PaymentSaga saga;

    @BeforeEach
    void setUp() {
        when(metrics.paymentScheduled()).thenReturn(mock(Counter.class));
        when(accounts.accountsOf(7L)).thenReturn(List.of(new AccountClient.AccountRef(42L, "CB42")));
        when(repo.save(any(Payment.class))).thenAnswer(i -> i.getArgument(0));
        when(stepsRepo.save(any(SagaStep.class))).thenAnswer(i -> { log.add(i.getArgument(0)); return i.getArgument(0); });
        PlatformTransactionManager tm = mock(PlatformTransactionManager.class);
        when(tm.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        saga = new PaymentSaga(repo, stepsRepo, accounts, billers, events, tm, clock);
    }

    private Payment payment(long id, Long customer, long account, String amount, LocalDate due) {
        Payment p = new Payment(customer, account, "electricity", "Electricity", new BigDecimal(amount), due);
        ReflectionTestUtils.setField(p, "id", id);
        when(repo.findById(id)).thenReturn(Optional.of(p));
        return p;
    }

    private static FeignException feign(int status, String body) {
        Request req = Request.create(Request.HttpMethod.POST, "/internal/accounts/42/debit", Map.of(), null, StandardCharsets.UTF_8, null);
        return FeignException.errorStatus("call", feign.Response.builder().status(status).reason("x").request(req)
                .body(body, StandardCharsets.UTF_8).headers(Map.of()).build());
    }

    private List<String> trail() {
        return log.stream().map(s -> s.getStep() + ":" + s.getOutcome()).toList();
    }

    @Test
    void lifecycleTransitionsAreGuarded() {
        Payment p = payment(1, 7L, 42, "100", today);
        assertThatThrownBy(() -> p.markPaid(LocalDateTime.now(), "x")).isInstanceOf(IllegalStateException.class);   // not debited yet
        assertThatThrownBy(p::markRefunded).isInstanceOf(IllegalStateException.class);
        p.markDebited();
        assertThatThrownBy(p::cancel).isInstanceOf(BankingException.Conflict.class);
        assertThatThrownBy(() -> p.markFailed("x")).isInstanceOf(IllegalStateException.class);
        p.markRefundPending("x".repeat(300));
        assertThat(p.getFailureReason()).hasSize(200);
        p.markRefunded();
        assertThat(p.getStatus()).isEqualTo(Payment.REFUNDED);
        assertThat(p.recordUnavailable()).isEqualTo(1);
        assertThat(p.getAttempts()).isEqualTo(1);
        Payment q = payment(2, null, 42, "5", null);
        q.assignCustomer(8L);
        q.assignCustomer(9L);
        assertThat(q.getCustomerId()).isEqualTo(8L);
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
    void happyPathDebitsThenSettles() throws Exception {
        Payment p = payment(1, 7L, 42, "1200", today);
        when(repo.work(eq(today), any())).thenReturn(List.of(p));
        when(billers.settle("electricity", new BigDecimal("1200"), "payment-1")).thenReturn("BILL-1");

        assertThat(saga.run()).isEqualTo(new PaymentSaga.Run(1, 0, 0, 0));

        assertThat(p.getStatus()).isEqualTo(Payment.PAID);
        assertThat(p.getBillerReference()).isEqualTo("BILL-1");
        assertThat(p.getPaidAt()).isEqualTo(LocalDateTime.now(clock));
        assertThat(trail()).containsExactly("DEBIT:DONE", "SETTLE:DONE");
        verify(accounts).debit(42L, new AccountClient.DebitRequest("payment-1", 7L, new BigDecimal("1200"), "Bill payment: Electricity"));
        verify(outbox).publish(eq(Events.PAYMENT_CREATED), eq("7"), argThat(e -> ((NotificationEvent) e).eventType().equals("PAYMENT_PAID")));
        verify(accounts, never()).refund(anyLong(), any());
    }

    @Test
    void billerRejectionIsCompensatedByARefund() throws Exception {
        Payment p = payment(2, 7L, 42, "6000", today);
        when(repo.work(eq(today), any())).thenReturn(List.of(p));
        when(billers.settle(any(), any(), any())).thenThrow(new BillerGateway.Rejected("The biller accepts at most 5000 per payment"));

        assertThat(saga.run()).isEqualTo(new PaymentSaga.Run(0, 0, 1, 0));

        assertThat(p.getStatus()).isEqualTo(Payment.REFUNDED);
        assertThat(p.getFailureReason()).isEqualTo("Biller rejected the payment: The biller accepts at most 5000 per payment");
        assertThat(trail()).containsExactly("DEBIT:DONE", "SETTLE:REJECTED", "REFUND:DONE");
        verify(accounts).refund(42L, new AccountClient.RefundRequest("refund-payment-2", "payment-2", 7L, new BigDecimal("6000"), "Refund: Electricity"));
        verify(outbox).publish(eq(Events.PAYMENT_CREATED), eq("7"), argThat(e -> ((NotificationEvent) e).eventType().equals("PAYMENT_REFUNDED")
                && ((NotificationEvent) e).message().contains("was refunded")));
    }

    @Test
    void anUnreachableBillerIsRetriedThenCompensated() throws Exception {
        Payment p = payment(3, 7L, 42, "100", today);
        when(repo.work(eq(today), any())).thenReturn(List.of(p));
        when(billers.settle(any(), any(), any())).thenThrow(new BillerGateway.Unavailable("Biller gas is not reachable"));

        for (int run = 1; run < PaymentSaga.MAX_SETTLE_ATTEMPTS; run++) {
            assertThat(saga.run().waiting()).isEqualTo(1);
            assertThat(p.getStatus()).isEqualTo(Payment.DEBITED);              // money held, biller retried next run
        }
        assertThat(saga.run().refunded()).isEqualTo(1);
        assertThat(p.getFailureReason()).isEqualTo("Biller unavailable after 5 attempts");
        assertThat(trail()).startsWith("DEBIT:DONE", "SETTLE:RETRY").endsWith("SETTLE:REJECTED", "REFUND:DONE");
        verify(accounts, times(1)).debit(anyLong(), any());                     // resumed, never debited again
    }

    @Test
    void insufficientFundsFailsWithoutMovingMoney() {
        Payment p = payment(4, 7L, 42, "99999", today);
        when(repo.work(eq(today), any())).thenReturn(List.of(p));
        when(accounts.debit(eq(42L), any())).thenThrow(feign(422, "{\"status\":422,\"message\":\"Insufficient funds\"}"));

        assertThat(saga.run()).isEqualTo(new PaymentSaga.Run(0, 1, 0, 0));
        assertThat(p.getStatus()).isEqualTo(Payment.FAILED);
        assertThat(p.getFailureReason()).isEqualTo("Insufficient funds");
        assertThat(trail()).containsExactly("DEBIT:REJECTED");
        verifyNoInteractions(billers);
    }

    @Test
    void outagesLeaveTheSagaWhereItIs() throws Exception {
        Payment notDebited = payment(5, 7L, 42, "10", today);
        Payment toRefund = payment(6, 7L, 42, "10", today);
        toRefund.markDebited();
        toRefund.markRefundPending("Biller rejected");
        Payment refused = payment(7, 7L, 42, "10", today);
        refused.markDebited();
        refused.markRefundPending("Biller rejected");
        when(repo.work(eq(today), any())).thenReturn(List.of(notDebited, toRefund, refused));
        when(accounts.debit(anyLong(), any())).thenThrow(new RuntimeException("circuit open", feign(503, "")));
        when(accounts.refund(anyLong(), argThat(r -> r != null && r.reference().equals("refund-payment-6")))).thenThrow(new RuntimeException("timeout"));
        when(accounts.refund(anyLong(), argThat(r -> r != null && r.reference().equals("refund-payment-7"))))
                .thenThrow(feign(404, "{\"message\":\"No bill payment payment-7 to refund\"}"));

        assertThat(saga.run()).isEqualTo(new PaymentSaga.Run(0, 0, 0, 3));
        assertThat(notDebited.getStatus()).isEqualTo(Payment.SCHEDULED);
        assertThat(toRefund.getStatus()).isEqualTo(Payment.REFUND_PENDING);
        assertThat(refused.getStatus()).isEqualTo(Payment.REFUND_PENDING);       // needs a person; logged as ERROR
        assertThat(trail()).containsExactly("DEBIT:RETRY", "REFUND:RETRY", "REFUND:RETRY");
    }

    @Test
    void legacyRowsGetTheirOwnerAndOrphansFail() throws Exception {
        Payment legacy = payment(8, null, 42, "10", null);
        Payment orphan = payment(9, null, 77, "10", null);
        when(repo.work(eq(today), any())).thenReturn(List.of(legacy, orphan));
        when(accounts.balances()).thenReturn(List.of(new AccountClient.Balance(42L, "CB42", 7L, BigDecimal.TEN)));
        when(billers.settle(any(), any(), any())).thenReturn("BILL-8");

        assertThat(saga.run()).isEqualTo(new PaymentSaga.Run(1, 1, 0, 0));
        assertThat(legacy.getCustomerId()).isEqualTo(7L);
        assertThat(orphan.getFailureReason()).isEqualTo("Account 77 not found");
        when(repo.work(eq(today), any())).thenReturn(List.of());
        assertThat(saga.run()).isEqualTo(new PaymentSaga.Run(0, 0, 0, 0));
    }

    @Test
    void simulatedBillers() throws Exception {
        SimulatedBillerGateway gw = new SimulatedBillerGateway(Set.of("gas"));
        assertThat(gw.settle("mobile", new BigDecimal("5000"), "payment-1")).startsWith("BILL-")
                .isEqualTo(gw.settle("mobile", new BigDecimal("5000"), "payment-1"));            // same reference → same confirmation
        assertThatThrownBy(() -> gw.settle("mobile", new BigDecimal("5000.01"), "p")).isInstanceOf(BillerGateway.Rejected.class)
                .hasMessage("The biller accepts at most 5000 per payment");
        assertThatThrownBy(() -> gw.settle("GAS", BigDecimal.ONE, "p")).isInstanceOf(BillerGateway.Unavailable.class);
        assertThat(gw.settle(null, new BigDecimal("100000"), "p")).isNotBlank();
        assertThatThrownBy(() -> gw.settle("unknown", new BigDecimal("100001"), "p")).isInstanceOf(BillerGateway.Rejected.class);
    }

    @Test
    void schedulingListingAndCancelling() {
        Payment p = service.schedule(alice, 42L, "mobile", "Mobile Recharge", new BigDecimal("399"), null);
        assertThat(p.getStatus()).isEqualTo(Payment.SCHEDULED);
        assertThat(p.getDueDate()).isEqualTo(LocalDate.now());
        verify(outbox).publish(eq(Events.PAYMENT_CREATED), eq("7"), argThat(e -> ((NotificationEvent) e).eventType().equals("PAYMENT_SCHEDULED")));
        assertThatThrownBy(() -> service.schedule(alice, 99L, null, null, BigDecimal.ONE, null)).isInstanceOf(BankingException.NotFound.class);
        assertThatThrownBy(() -> service.schedule(alice, 42L, null, null, BigDecimal.ONE, LocalDate.now().minusDays(1)))
                .isInstanceOf(BankingException.RuleViolation.class);

        Payment mine = payment(1, 7L, 42, "100", today);
        Payment legacy = payment(2, null, 42, "50", null);
        payment(3, 8L, 77, "5", today);
        when(repo.mine(eq(7L), any())).thenReturn(List.of(mine, legacy));
        assertThat(service.list(alice)).hasSize(2);
        assertThat(service.get(alice, 2L)).isSameAs(legacy);
        assertThatThrownBy(() -> service.get(alice, 3L)).isInstanceOf(BankingException.NotFound.class);
        when(stepsRepo.findByPaymentIdOrderByIdAsc(1L)).thenReturn(List.of(new SagaStep(1L, SagaStep.Step.DEBIT, SagaStep.Outcome.DONE, "ok")));
        assertThat(service.steps(alice, 1L)).hasSize(1);
        assertThat(service.cancel(alice, 1L).getStatus()).isEqualTo(Payment.CANCELLED);
        when(accounts.accountsOf(7L)).thenReturn(List.of());
        service.list(alice);
        verify(repo).mine(7L, Set.of(-1L));
    }

    @Test
    void errorHelpers() {
        assertThat(PaymentSaga.messageOf(feign(404, "{\"message\":\"Account 42 not found\"}"))).isEqualTo("Account 42 not found");
        assertThat(PaymentSaga.messageOf(feign(409, "nope"))).isEqualTo("Declined by the bank (HTTP 409)");
        assertThat(PaymentSaga.messageOf(null)).isEqualTo("Declined by the bank");
        assertThat(PaymentSaga.feignCause(new RuntimeException("x"))).isNull();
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
        when(svc.steps(any(), eq(9L))).thenReturn(List.of(new SagaStep(9L, SagaStep.Step.SETTLE, SagaStep.Outcome.REJECTED, "Biller rejected")));

        mvc.perform(get("/api/v1/payments").header("X-User-Id", "7")).andExpect(jsonPath("$[0].status").value("SCHEDULED"));
        mvc.perform(get("/api/v1/payments/9").header("X-User-Id", "7")).andExpect(jsonPath("$.billerName").value("Electricity"));
        mvc.perform(get("/api/v1/payments/9/steps").header("X-User-Id", "7"))
                .andExpect(jsonPath("$[0].step").value("SETTLE")).andExpect(jsonPath("$[0].outcome").value("REJECTED"));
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
