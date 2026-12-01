package com.example.platform.idempotency;

import jakarta.persistence.*;

import java.time.Instant;

/** The stored outcome of a request made with an Idempotency-Key. */
@Entity
@Table(name = "idempotency_record", uniqueConstraints = @UniqueConstraint(name = "uk_idem_scope_key", columnNames = {"scope", "idemKey"}))
public class IdempotencyRecord {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, length = 80)
    private String scope;
    @Column(nullable = false, length = 100)
    private String idemKey;
    @Column(nullable = false, length = 64)
    private String requestHash;
    /** 0 while the first request is still running. */
    private int status;
    @Lob
    @Column(columnDefinition = "TEXT")
    private String body;
    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    protected IdempotencyRecord() {
    }

    IdempotencyRecord(String scope, String idemKey, String requestHash) {
        this.scope = scope;
        this.idemKey = idemKey;
        this.requestHash = requestHash;
    }

    public Long getId() { return id; }
    public String getScope() { return scope; }
    public String getIdemKey() { return idemKey; }
    public String getRequestHash() { return requestHash; }
    public int getStatus() { return status; }
    public String getBody() { return body; }
    public Instant getCreatedAt() { return createdAt; }

    void complete(int status, String body) {
        this.status = status;
        this.body = body;
    }
}
