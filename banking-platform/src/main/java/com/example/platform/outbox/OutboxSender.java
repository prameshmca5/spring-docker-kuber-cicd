package com.example.platform.outbox;

/** Sends one stored event to Kafka and waits for the broker's acknowledgement. */
@FunctionalInterface
public interface OutboxSender {
    void send(OutboxEvent event) throws Exception;
}
