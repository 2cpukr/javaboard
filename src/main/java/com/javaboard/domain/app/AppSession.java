package com.javaboard.domain.app;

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
 * One signed-in device of the member app (V49 {@code app_sessions}). Holds only the SHA-256 hashes of its tokens; both
 * change at every refresh ({@link #renew}). The row holds the user's id rather than the entity: a purged member's rows
 * are deleted by {@code AppSessionMemberCleaner}.
 */
@Entity
@Table(name = "app_sessions", uniqueConstraints = {
        @UniqueConstraint(name = "uq_app_sessions_access", columnNames = "access_token_hash"),
        @UniqueConstraint(name = "uq_app_sessions_refresh", columnNames = "refresh_token_hash"),
        @UniqueConstraint(name = "uq_app_sessions_family", columnNames = "token_family_hash")})
public class AppSession {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "access_token_hash", nullable = false, length = 64)
    private String accessTokenHash;

    @Column(name = "refresh_token_hash", nullable = false, length = 64)
    private String refreshTokenHash;

    /** The part every refresh token of this sign-in shares (V115), to recognize one used before. */
    @Column(name = "token_family_hash", length = 64)
    private String tokenFamilyHash;

    /** When the tokens last changed (V115). */
    @Column(name = "refreshed_at")
    private Instant refreshedAt;

    @Column(name = "password_fingerprint", nullable = false, length = 64)
    private String passwordFingerprint;

    @Column(name = "access_expires_at", nullable = false)
    private Instant accessExpiresAt;

    @Column(name = "refresh_expires_at", nullable = false)
    private Instant refreshExpiresAt;

    @Column(name = "device_name", length = 100)
    private String deviceName;

    /** The device's Firebase Cloud Messaging token, when the app registered one (V51). */
    @Column(name = "push_token", length = 512)
    private String pushToken;

    /** The AI app (MCP connector) this sign-in is for (V63); {@code null} for the member app. */
    @Column(name = "mcp_client_id")
    private Long mcpClientId;

    /** The member lets that AI app write posts and comments too (V160); never for the member app. */
    @Column(name = "mcp_write", nullable = false)
    private boolean mcpWrite;

    /** What the member signed in with (V217, {@code security/SignedInWith}): "username" or the SNS's id; {@code null} before that and for an AI app. */
    @Column(name = "sign_in_method", length = 20)
    private String signInMethod;

    @Column(name = "ip_address", nullable = false, length = 45)
    private String ipAddress;

    @Column(name = "user_agent", length = 300)
    private String userAgent;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected AppSession() {
    }

    public AppSession(Long userId, String passwordFingerprint, String deviceName, String ipAddress, String userAgent) {
        this(userId, passwordFingerprint, deviceName, null, false, ipAddress, userAgent);
    }

    public void signedInWith(String method) {
        this.signInMethod = method;
    }

    /** A sign-in of the AI app {@code mcpClientId} (MCP connector), or of the member app when it is {@code null}. */
    public AppSession(Long userId, String passwordFingerprint, String deviceName, Long mcpClientId, boolean mcpWrite,
                      String ipAddress, String userAgent) {
        this.userId = userId;
        this.mcpClientId = mcpClientId;
        this.mcpWrite = mcpClientId != null && mcpWrite;
        this.passwordFingerprint = passwordFingerprint;
        this.deviceName = deviceName;
        this.ipAddress = ipAddress;
        this.userAgent = userAgent;
    }

    /** New tokens (their hashes) and when each runs out; the old tokens stop working. */
    public void renew(String accessTokenHash, Instant accessExpiresAt, String refreshTokenHash, String tokenFamilyHash,
                      Instant refreshExpiresAt, String ipAddress, String userAgent) {
        this.tokenFamilyHash = tokenFamilyHash;
        this.refreshedAt = Instant.now();
        this.accessTokenHash = accessTokenHash;
        this.accessExpiresAt = accessExpiresAt;
        this.refreshTokenHash = refreshTokenHash;
        this.refreshExpiresAt = refreshExpiresAt;
        this.ipAddress = ipAddress;
        this.userAgent = userAgent;
    }

    /** Keeps this sign-in after the member changed the password from it (the account's new fingerprint). */
    public void keepWithPassword(String passwordFingerprint) {
        this.passwordFingerprint = passwordFingerprint;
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
    public Long getUserId() { return userId; }
    public String getAccessTokenHash() { return accessTokenHash; }
    public String getRefreshTokenHash() { return refreshTokenHash; }
    public Instant getRefreshedAt() { return refreshedAt; }
    public String getPasswordFingerprint() { return passwordFingerprint; }
    public Instant getAccessExpiresAt() { return accessExpiresAt; }
    public Instant getRefreshExpiresAt() { return refreshExpiresAt; }
    public String getDeviceName() { return deviceName; }
    public String getPushToken() { return pushToken; }
    public Long getMcpClientId() { return mcpClientId; }

    /** The device's push token; {@code null} stops pushes to it. */
    public void changePushToken(String pushToken) {
        this.pushToken = pushToken;
    }
    public String getIpAddress() { return ipAddress; }
    public String getUserAgent() { return userAgent; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
