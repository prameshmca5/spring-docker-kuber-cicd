package com.example.platform.outbox;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import io.micrometer.tracing.propagation.Propagator;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.Map;

/**
 * Transactional outbox: call {@link #publish} inside the business
 * transaction. The message is stored in the same database commit as the
 * change (both or neither), and {@link OutboxRelay} sends it to Kafka
 * afterwards, retrying until Kafka accepts it. No lost events when Kafka is
 * down, no events for changes that rolled back.
 */
public class Outbox {
    private final OutboxRepository repository;
    private final ObjectMapper mapper;
    private final ObjectProvider<Tracer> tracer;
    private final ObjectProvider<Propagator> propagator;

    public Outbox(OutboxRepository repository, ObjectMapper mapper, ObjectProvider<Tracer> tracer, ObjectProvider<Propagator> propagator) {
        this.repository = repository;
        this.mapper = mapper;
        this.tracer = tracer;
        this.propagator = propagator;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public OutboxEvent publish(String topic, String key, Object payload) {
        try {
            return repository.save(new OutboxEvent(topic, key, mapper.writeValueAsString(payload), currentTraceparent()));
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException("Outbox payload is not serializable: " + payload, e);
        }
    }

    String currentTraceparent() {
        Tracer t = tracer.getIfAvailable();
        Propagator p = propagator.getIfAvailable();
        Span span = t == null ? null : t.currentSpan();
        if (span == null || p == null) {
            return null;
        }
        Map<String, String> carrier = new HashMap<>();
        p.inject(span.context(), carrier, Map::put);
        return carrier.get("traceparent");
    }
}
