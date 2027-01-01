package com.javaboard.domain.app;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;

/**
 * A one-time code that hands an SNS sign-in finished in the app's browser to the app (V50 {@code app_sign_in_codes}):
 * the SHA-256 of the code, the app's PKCE challenge and when it runs out. Deleted when used; a purged member's rows
 * go with {@code AppSessionMemberCleaner}.
 */
@Entity
@Table(name = "app_sign_in_codes", uniqueConstraints =
        @UniqueConstraint(name = "uq_app_sign_in_codes_code", columnNames = "code_hash"))
public class AppSignInCode {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "code_hash", nullable = false, length = 64)
    private String codeHash;

    @Column(name = "challenge", nullable = false, length = 64)
    private String challenge;

    /** The SNS the member signed in with (V217), for the app's sign-in; {@code null} for a ticket of another kind. */
    @Column(name = "sign_in_method", length = 20)
    private String signInMethod;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected AppSignInCode() {
    }

    public AppSignInCode(Long userId, String signInMethod, String codeHash, String challenge, Instant expiresAt) {
        this.userId = userId;
        this.signInMethod = signInMethod;
        this.codeHash = codeHash;
        this.challenge = challenge;
        this.expiresAt = expiresAt;
    }

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public Long getId() { return id; }
    public Long getUserId() { return userId; }
    public String getSignInMethod() { return signInMethod; }
    public String getCodeHash() { return codeHash; }
    public String getChallenge() { return challenge; }
    public Instant getExpiresAt() { return expiresAt; }
    public Instant getCreatedAt() { return createdAt; }
}
