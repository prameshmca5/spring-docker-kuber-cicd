package com.example.platform.outbox;

import jakarta.persistence.*;

import java.time.Instant;

/** One Kafka message waiting to be sent (or sent), stored with the business change. */
@Entity
@Table(name = "outbox_event", indexes = @Index(name = "ix_outbox_unsent", columnList = "sentAt,id"))
public class OutboxEvent {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, length = 120)
    private String topic;
    @Column(length = 120)
    private String messageKey;
    @Lob
    @Column(nullable = false, columnDefinition = "TEXT")
    private String payload;
    /** W3C traceparent of the request that created it, so consumers continue that trace. */
    @Column(length = 64)
    private String traceparent;
    @Column(nullable = false)
    private Instant createdAt = Instant.now();
    private Instant sentAt;
    private int attempts;
    @Column(length = 500)
    private String lastError;

    protected OutboxEvent() {
    }

    public OutboxEvent(String topic, String messageKey, String payload, String traceparent) {
        this.topic = topic;
        this.messageKey = messageKey;
        this.payload = payload;
        this.traceparent = traceparent;
    }

    public Long getId() { return id; }
    public String getTopic() { return topic; }
    public String getMessageKey() { return messageKey; }
    public String getPayload() { return payload; }
    public String getTraceparent() { return traceparent; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getSentAt() { return sentAt; }
    public int getAttempts() { return attempts; }
    public String getLastError() { return lastError; }

    void markSent(Instant at) {
        this.sentAt = at;
        this.lastError = null;
    }

    void markFailed(String error) {
        this.attempts++;
        this.lastError = error == null ? null : error.substring(0, Math.min(500, error.length()));
    }
}
