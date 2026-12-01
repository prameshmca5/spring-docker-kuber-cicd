package com.example.platform;

import com.example.platform.config.PlatformDefaults;
import com.example.platform.idempotency.Idempotency;
import com.example.platform.idempotency.IdempotencyRepository;
import com.example.platform.outbox.Outbox;
import com.example.platform.outbox.OutboxEvent;
import com.example.platform.outbox.OutboxRelay;
import com.example.platform.outbox.OutboxRepository;
import com.example.platform.outbox.OutboxSender;
import com.example.platform.web.BankingException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.core.env.Environment;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.IllegalTransactionStateException;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Outbox and idempotency against a real (H2) database, as a service would use them. */
@SpringBootTest(classes = com.example.testapp.PlatformTestApp.class, properties = {
        "platform.outbox.enabled=true", "platform.idempotency.enabled=true",
        "platform.outbox.relay-interval-ms=3600000",
        "spring.datasource.url=jdbc:h2:mem:platform;DB_CLOSE_DELAY=-1", "spring.jpa.hibernate.ddl-auto=create-drop",
        "management.tracing.enabled=false"})
class PersistenceFeaturesTest {

    @MockBean OutboxSender sender;
    @Autowired Outbox outbox;
    @Autowired OutboxRelay relay;
    @Autowired OutboxRepository outboxRepository;
    @Autowired Idempotency idempotency;
    @Autowired IdempotencyRepository idempotencyRepository;
    @Autowired TransactionTemplate tx;
    @Autowired Environment environment;

    @BeforeEach
    void clean() {
        outboxRepository.deleteAll();
        idempotencyRepository.deleteAll();
    }

    @Test
    void outboxStoresInTheCallersTransactionAndOnlyThere() {
        tx.executeWithoutResult(s -> outbox.publish("payment.created", "7", Map.of("amount", 10)));
        assertThat(outboxRepository.countBySentAtIsNull()).isEqualTo(1);
        OutboxEvent e = outboxRepository.findAll().get(0);
        assertThat(e.getPayload()).isEqualTo("{\"amount\":10}");
        assertThat(e.getMessageKey()).isEqualTo("7");
        assertThat(e.getCreatedAt()).isNotNull();

        // Outside a transaction: refused (it must commit with the business change).
        assertThatThrownBy(() -> outbox.publish("t", "k", Map.of())).isInstanceOf(IllegalTransactionStateException.class);
        // Rolled back with the business change.
        tx.executeWithoutResult(s -> { outbox.publish("t", "k", Map.of()); s.setRollbackOnly(); });
        assertThat(outboxRepository.count()).isEqualTo(1);
        assertThatThrownBy(() -> tx.executeWithoutResult(s -> outbox.publish("t", "k", new Object() { public Object getSelf() { return this; } })))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void relaySendsInOrderAndRetriesFailures() throws Exception {
        tx.executeWithoutResult(s -> {
            outbox.publish("a", "1", Map.of("n", 1));
            outbox.publish("a", "2", Map.of("n", 2));
        });
        doThrow(new RuntimeException("broker down")).doNothing().when(sender).send(any());

        assertThat(relay.relay()).isZero();                 // first fails: batch stops, order kept
        OutboxEvent first = outboxRepository.findAll().get(0);
        assertThat(first.getAttempts()).isEqualTo(1);
        assertThat(first.getLastError()).isEqualTo("broker down");
        assertThat(outboxRepository.countBySentAtIsNull()).isEqualTo(2);

        assertThat(relay.relay()).isEqualTo(2);
        assertThat(outboxRepository.countBySentAtIsNull()).isZero();
        assertThat(outboxRepository.findAll()).allSatisfy(e -> assertThat(e.getSentAt()).isNotNull());
        assertThat(relay.purge()).isZero();                 // sent ones are kept a week
    }

    @Test
    void sameKeyAndBodyReplaysWithoutRunningAgain() {
        AtomicInteger runs = new AtomicInteger();
        Map<String, Object> req = Map.of("to", "CB1", "amount", 5);
        ResponseEntity<?> first = idempotency.execute("transfer:7", "k-1", req, () -> ResponseEntity.ok(Map.of("run", runs.incrementAndGet())));
        ResponseEntity<?> second = idempotency.execute("transfer:7", "k-1", req, () -> ResponseEntity.ok(Map.of("run", runs.incrementAndGet())));

        assertThat(runs).hasValue(1);
        assertThat(first.getBody()).isEqualTo(Map.of("run", 1));
        assertThat(second.getBody()).hasToString("{\"run\":1}");
        assertThat(second.getHeaders().getFirst("Idempotent-Replay")).isEqualTo("true");
        // Same key in another scope (another customer) is independent.
        idempotency.execute("transfer:8", "k-1", req, () -> ResponseEntity.ok(Map.of("run", runs.incrementAndGet())));
        assertThat(runs).hasValue(2);
    }

    @Test
    void keyReuseWithAnotherBodyIsRefused() {
        idempotency.execute("s", "k", Map.of("a", 1), () -> ResponseEntity.ok("x"));
        assertThatThrownBy(() -> idempotency.execute("s", "k", Map.of("a", 2), () -> ResponseEntity.ok("y")))
                .isInstanceOf(BankingException.RuleViolation.class).hasMessageContaining("different request");
    }

    @Test
    void failedRequestsAreNotStoredSoTheyCanBeRetried() {
        assertThatThrownBy(() -> idempotency.execute("s", "k", Map.of(), () -> { throw new BankingException.RuleViolation("no funds", List.of()); }))
                .isInstanceOf(BankingException.RuleViolation.class);
        assertThat(idempotencyRepository.count()).isZero();
        assertThat(idempotency.execute("s", "k", Map.of(), () -> ResponseEntity.status(201).body("ok")).getStatusCode().value()).isEqualTo(201);
    }

    @Test
    void noKeyMeansNoIdempotencyAndLongKeysAreRefused() {
        AtomicInteger runs = new AtomicInteger();
        idempotency.execute("s", null, Map.of(), () -> ResponseEntity.ok(runs.incrementAndGet()));
        idempotency.execute("s", " ", Map.of(), () -> ResponseEntity.ok(runs.incrementAndGet()));
        assertThat(runs).hasValue(2);
        assertThat(idempotencyRepository.count()).isZero();
        assertThatThrownBy(() -> idempotency.execute("s", "x".repeat(101), Map.of(), () -> ResponseEntity.ok(1)))
                .isInstanceOf(BankingException.RuleViolation.class);
        assertThat(idempotency.purge()).isZero();
    }

    @Test
    void aRequestStillRunningIsAConflict() {
        assertThatThrownBy(() -> idempotency.execute("s", "k", Map.of(), () ->
                idempotency.execute("s", "k", Map.of(), () -> ResponseEntity.ok("inner"))))
                .isInstanceOf(BankingException.Conflict.class);
    }

    @Test
    void resilienceDefaultsAreApplied() {
        assertThat(environment.getProperty("spring.cloud.openfeign.circuitbreaker.enabled")).isEqualTo("true");
        assertThat(environment.getProperty("resilience4j.timelimiter.configs.default.timeout-duration")).isEqualTo("5s");
        assertThat(new PlatformDefaults()).isNotNull();
    }
}
