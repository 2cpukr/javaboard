package com.javaboard.domain.request;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * A member's request that must not be done twice ({@code request_keys}, V118): which request it was and, once done, the
 * answer it got. Deleted a day later.
 */
@Entity
@Table(name = "request_keys")
public class RequestKey {

    @EmbeddedId
    private RequestKeyId id;

    /** What was asked and where, e.g. {@code comment:free:12}. */
    @Column(name = "request", nullable = false, updatable = false, length = 200)
    private String request;

    /** The answer as JSON. */
    @Column(name = "answer", length = 1000)
    private String answer;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected RequestKey() {
    }

    public RequestKey(RequestKeyId id, String request) {
        this.id = id;
        this.request = request;
    }

    @PrePersist
    protected void onCreate() {
        createdAt = Instant.now();
    }

    public RequestKeyId getId() { return id; }

    public String getRequest() { return request; }

    public String getAnswer() { return answer; }

    public Instant getCreatedAt() { return createdAt; }
}
