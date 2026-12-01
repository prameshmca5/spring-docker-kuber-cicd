package com.example.platform.outbox;

import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringSerializer;
import org.springframework.boot.autoconfigure.kafka.KafkaProperties;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

/**
 * Kafka side of the relay: the stored JSON as a string value, plus the original
 * request's traceparent header. Its own template (not a bean), so the
 * service's KafkaTemplate and Boot's auto-configuration are untouched; no
 * observation here, the stored traceparent is what consumers continue.
 */
public class KafkaOutboxSender implements OutboxSender {
    private final KafkaTemplate<String, String> template;

    public KafkaOutboxSender(KafkaProperties properties) {
        this(new KafkaTemplate<>(new DefaultKafkaProducerFactory<>(properties.buildProducerProperties(null),
                new StringSerializer(), new StringSerializer())));
    }

    KafkaOutboxSender(KafkaTemplate<String, String> template) {
        this.template = template;
    }

    @Override
    public void send(OutboxEvent event) throws Exception {
        ProducerRecord<String, String> record = new ProducerRecord<>(event.getTopic(), event.getMessageKey(), event.getPayload());
        if (event.getTraceparent() != null) {
            record.headers().add("traceparent", event.getTraceparent().getBytes(StandardCharsets.UTF_8));
        }
        template.send(record).get(10, TimeUnit.SECONDS);
    }
}
