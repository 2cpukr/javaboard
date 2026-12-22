package com.javaboard.domain.request;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

import java.io.Serializable;
import java.util.Objects;

/** A member's request, by the key their app gave it. */
@Embeddable
public class RequestKeyId implements Serializable {

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "request_key", nullable = false, length = 64)
    private String key;

    protected RequestKeyId() {
    }

    public RequestKeyId(Long userId, String key) {
        this.userId = userId;
        this.key = key;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof RequestKeyId id && Objects.equals(userId, id.userId) && Objects.equals(key, id.key);
    }

    @Override
    public int hashCode() {
        return Objects.hash(userId, key);
    }
}
