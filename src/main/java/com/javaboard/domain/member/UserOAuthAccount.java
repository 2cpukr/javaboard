package com.javaboard.domain.member;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(
    name = "user_oauth_accounts",
    uniqueConstraints = @UniqueConstraint(name = "uq_oauth_provider_user", columnNames = {"provider", "provider_user_id"})
)
public class UserOAuthAccount {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false, length = 30)
    private String provider;

    @Column(name = "provider_user_id", nullable = false, length = 191)
    private String providerUserId;

    @Column(name = "provider_email", length = 120)
    private String providerEmail;

    @Column(name = "connected_at", nullable = false, updatable = false)
    private Instant connectedAt;

    @Column(name = "last_login_at")
    private Instant lastLoginAt;

    /** When the member ended the connection at the SNS itself while this is their only way in; signing in with it again clears it. */
    @Column(name = "disconnected_at")
    private Instant disconnectedAt;

    /** What ending the connection at the SNS takes when the member withdraws (Apple only); worth nothing without the site's own key there. */
    @Column(name = "revoke_token", length = 1000)
    private String revokeToken;

    protected UserOAuthAccount() {
    }

    public UserOAuthAccount(User user, String provider, String providerUserId, String providerEmail) {
        this.user = user;
        this.provider = provider;
        this.providerUserId = providerUserId;
        this.providerEmail = providerEmail;
    }

    @PrePersist
    protected void onCreate() {
        if (this.connectedAt == null) {
            this.connectedAt = Instant.now();
        }
    }

    public Long getId() { return id; }
    public User getUser() { return user; }
    public String getProvider() { return provider; }
    public String getProviderUserId() { return providerUserId; }
    public String getProviderEmail() { return providerEmail; }
    public Instant getConnectedAt() { return connectedAt; }
    public Instant getLastLoginAt() { return lastLoginAt; }
    public Instant getDisconnectedAt() { return disconnectedAt; }

    public String getRevokeToken() { return revokeToken; }

    public void setProviderEmail(String providerEmail) { this.providerEmail = providerEmail; }
    public void setLastLoginAt(Instant lastLoginAt) { this.lastLoginAt = lastLoginAt; }
    public void setDisconnectedAt(Instant disconnectedAt) { this.disconnectedAt = disconnectedAt; }
    public void setRevokeToken(String revokeToken) { this.revokeToken = revokeToken; }
}
