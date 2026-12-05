package com.example.platform.outbox;

import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.autoconfigure.kafka.KafkaProperties;
import org.springframework.kafka.core.KafkaTemplate;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class KafkaOutboxSenderTest {

    @Test
    @SuppressWarnings("unchecked")
    void sendsThePayloadWithTheOriginalTrace() throws Exception {
        KafkaTemplate<String, String> template = mock(KafkaTemplate.class);
        when(template.send(any(ProducerRecord.class))).thenReturn(CompletableFuture.completedFuture(null));
        KafkaOutboxSender sender = new KafkaOutboxSender(template);

        sender.send(new OutboxEvent("payment.created", "7", "{\"a\":1}", "00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01"));
        sender.send(new OutboxEvent("payment.created", "8", "{}", null));

        ArgumentCaptor<ProducerRecord<String, String>> sent = ArgumentCaptor.forClass(ProducerRecord.class);
        verify(template, times(2)).send(sent.capture());
        ProducerRecord<String, String> first = sent.getAllValues().get(0);
        assertThat(first.topic()).isEqualTo("payment.created");
        assertThat(first.key()).isEqualTo("7");
        assertThat(first.value()).isEqualTo("{\"a\":1}");
        assertThat(new String(first.headers().lastHeader("traceparent").value(), StandardCharsets.UTF_8)).startsWith("00-4bf92f");
        assertThat(sent.getAllValues().get(1).headers().lastHeader("traceparent")).isNull();
        assertThat(new KafkaOutboxSender(new KafkaProperties())).isNotNull();
    }

    @Test
    void relayReadsTheTraceIdFromTraceparent() {
        assertThat(OutboxRelay.traceIdOf("00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01")).isEqualTo("4bf92f3577b34da6a3ce929d0e0e4736");
        assertThat(OutboxRelay.traceIdOf(null)).isNull();
        assertThat(OutboxRelay.traceIdOf("garbage")).isNull();
    }
}
