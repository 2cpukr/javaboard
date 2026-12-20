package com.javaboard.domain.member;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "user_consents")
public class UserConsent {

    @EmbeddedId
    private UserConsentId id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @MapsId("userId")
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false)
    private Boolean agreed = false;

    @Column(name = "agreed_at")
    private Instant agreedAt;

    /** When the two-yearly reminder of the marketing consent was last sent (V98; the marketing row only). */
    @Column(name = "noticed_at")
    private Instant noticedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected UserConsent() {
    }

    public UserConsent(User user, String consentType, Boolean agreed) {
        this.user = user;
        this.id = new UserConsentId(user.getId(), consentType);
        this.agreed = agreed;
        if (Boolean.TRUE.equals(agreed)) {
            this.agreedAt = Instant.now();
        }
    }

    @PrePersist
    protected void onCreate() {
        if (this.id == null && this.user != null && this.id != null) {
            this.id = new UserConsentId(this.user.getId(), this.id.getConsentType());
        }
        Instant now = Instant.now();
        if (this.createdAt == null) {
            this.createdAt = now;
        }
        if (this.updatedAt == null) {
            this.updatedAt = now;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public UserConsentId getId() { return id; }
    public User getUser() { return user; }
    public Boolean getAgreed() { return agreed; }
    public Instant getAgreedAt() { return agreedAt; }
    public Instant getNoticedAt() { return noticedAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    /** Agrees or withdraws; {@code agreed_at} is when the member last agreed (cleared on withdrawal, see {@code updated_at}). */
    public void updateConsent(Boolean agreed) {
        this.agreed = agreed;
        this.agreedAt = Boolean.TRUE.equals(agreed) ? Instant.now() : null;
    }

    /** The two-yearly reminder was sent (or the consent withdrawn instead) at {@code at}. */
    public void noticed(Instant at) {
        this.noticedAt = at;
    }
}
