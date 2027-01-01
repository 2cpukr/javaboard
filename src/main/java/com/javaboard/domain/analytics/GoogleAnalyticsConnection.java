package com.javaboard.domain.analytics;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;

/** The Google account whose Analytics the admin screen reads (V218 {@code google_analytics_connections}, one row at most). */
@Entity
@Table(name = "google_analytics_connections")
public class GoogleAnalyticsConnection {

    /** The longest {@link #refreshToken} that is stored. */
    public static final int LONGEST_TOKEN = 3000;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "email", nullable = false, updatable = false, length = 320)
    private String email;

    /** Sealed ({@code SecretBox}); never shown or logged. */
    @Column(name = "refresh_token", nullable = false, updatable = false, length = LONGEST_TOKEN)
    private String refreshToken;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected GoogleAnalyticsConnection() {
    }

    public GoogleAnalyticsConnection(String email, String refreshToken) {
        this.email = email;
        this.refreshToken = refreshToken;
    }

    @PrePersist
    void created() {
        createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public String getEmail() { return email; }
    public String getRefreshToken() { return refreshToken; }
    public Instant getCreatedAt() { return createdAt; }
}
