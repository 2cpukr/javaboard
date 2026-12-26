package com.javaboard.domain.mcp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;

/**
 * A one-time code a member's browser carries back to an AI app after the member allowed it (V63
 * {@code mcp_auth_codes}, OAuth authorization code with PKCE S256): the SHA-256 of the code, who allowed which app,
 * the address it was sent to and the app's challenge. Deleted when used; a purged member's rows go with
 * {@code McpMemberCleaner}.
 */
@Entity
@Table(name = "mcp_auth_codes", uniqueConstraints =
        @UniqueConstraint(name = "uq_mcp_auth_codes_hash", columnNames = "code_hash"))
public class McpAuthCode {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "code_hash", nullable = false, length = 64)
    private String codeHash;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "client_id", nullable = false)
    private Long clientId;

    @Column(name = "redirect_uri", nullable = false, length = 500)
    private String redirectUri;

    @Column(name = "challenge", nullable = false, length = 43)
    private String challenge;

    /** The member also lets the app write posts and comments (V160). */
    @Column(name = "write_allowed", nullable = false)
    private boolean writeAllowed;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected McpAuthCode() {
    }

    public McpAuthCode(String codeHash, Long userId, Long clientId, String redirectUri, String challenge,
                       boolean writeAllowed, Instant expiresAt) {
        this.writeAllowed = writeAllowed;
        this.codeHash = codeHash;
        this.userId = userId;
        this.clientId = clientId;
        this.redirectUri = redirectUri;
        this.challenge = challenge;
        this.expiresAt = expiresAt;
    }

    @PrePersist
    protected void onCreate() {
        var now = Instant.now();
        if (createdAt == null) {
            createdAt = now;
        }
        updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }

    public Long getId() { return id; }
    public String getCodeHash() { return codeHash; }
    public Long getUserId() { return userId; }
    public Long getClientId() { return clientId; }
    public String getRedirectUri() { return redirectUri; }
    public String getChallenge() { return challenge; }
    public boolean isWriteAllowed() { return writeAllowed; }
    public Instant getExpiresAt() { return expiresAt; }
}
