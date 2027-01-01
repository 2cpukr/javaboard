package com.javaboard.domain.member;

import jakarta.persistence.Enumerated;
import jakarta.persistence.EnumType;
import jakarta.persistence.*;
import org.hibernate.annotations.DynamicUpdate;
import java.time.Instant;

/**
 * A member or administrator account. Saved with only the changed columns ({@link DynamicUpdate}): points and unread
 * counts change by direct, locked updates, and saving another column must never write back an older copy of them.
 */
@Entity
@DynamicUpdate
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 50)
    private String username;

    /** The random id pages and the app API show instead of the username or this id ({@link MemberPublicId}). */
    @Column(name = "public_id", unique = true, length = MemberPublicId.LENGTH)
    private String publicId;

    /** {@code null} for an account made through SNS sign-up until the member sets a password. */
    @Column(name = "password_hash", length = 255)
    private String passwordHash;

    /** Whether the username was generated at SNS sign-up and may still be changed (once). */
    @Column(name = "username_generated", nullable = false)
    private Boolean usernameGenerated = false;

    @Column(name = "member_level", nullable = false)
    private Integer memberLevel = 2;

    /**
     * Whether the member signed up while emails had to be verified and still has to do it (V114): only such a sign-up is
     * cancelled when it is never verified, not a member put on level 1 later.
     */
    @org.hibernate.annotations.ColumnDefault("false")
    @Column(name = "signup_pending", nullable = false)
    private Boolean signupPending = false;

    /**
     * Whether the member was put on level 1 for changing their email and gets level 2 back once it is verified (V117),
     * however often they correct it first; unlike {@link #signupPending} nothing cancels such a member.
     */
    @org.hibernate.annotations.ColumnDefault("false")
    @Column(name = "email_change_pending", nullable = false)
    private Boolean emailChangePending = false;

    @Column(nullable = false)
    private Long points = 0L;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MemberStatus status = MemberStatus.ACTIVE;

    @Column(name = "withdrawn_at")
    private Instant withdrawnAt;

    /** When the withdrawn member was purged (only the empty former member stays, {@link #forget}); null before. */
    @Column(name = "purged_at")
    private Instant purgedAt;

    @Column(name = "totp_enabled", nullable = false)
    private Boolean totpEnabled = false;

    @Column(name = "totp_secret_enc", length = 255)
    private String totpSecretEnc;

    /** The 30-second step of the last accepted OTP code (V46), so a code is never accepted twice. */
    @Column(name = "totp_last_step")
    private Long totpLastStep;

    /** The GitHub account (V97) an administrator signs in with instead of OTP: its number, which never changes. */
    @Column(name = "github_id", unique = true)
    private Long githubId;

    /** That GitHub account's name when it was linked, only to show which account it is. */
    @Column(name = "github_login", length = 39)
    private String githubLogin;

    @Column(name = "failed_login_count", nullable = false)
    private Integer failedLoginCount = 0;

    @Column(name = "locked_until")
    private Instant lockedUntil;

    /** When the current window of counted sign-in failures began (V19); null while none are counted. */
    @Column(name = "login_failed_since")
    private Instant loginFailedSince;

    @Column(name = "last_login_at")
    private Instant lastLoginAt;

    @Column(name = "last_login_ip", length = 45)
    private String lastLoginIp;

    /** When the member was told that the account goes for not coming any more (V215, {@code IdleMemberCleanup}). */
    @Column(name = "idle_noticed_at", updatable = false)
    private Instant idleNoticedAt;

    @Column(name = "terms_agreed_at")
    private Instant termsAgreedAt;

    /*
     * Unread counts (V53), changed only by direct updates (UnreadCounters) so that saving the account never writes back
     * an older number: inserted as 0, never updated from here.
     */
    @Column(name = "unread_notifications", nullable = false, updatable = false)
    private int unreadNotifications = 0;

    @Column(name = "unread_messages", nullable = false, updatable = false)
    private int unreadMessages = 0;

    @Column(name = "unread_synced_at", updatable = false)
    private Instant unreadSyncedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected User() {
    }

    public User(String username, String passwordHash) {
        this.username = username;
        this.passwordHash = passwordHash;
    }

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        if (this.createdAt == null) {
            this.createdAt = now;
        }
        if (this.updatedAt == null) {
            this.updatedAt = now;
        }
        if (this.publicId == null) {
            this.publicId = MemberPublicId.generate();
        }
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public Long getId() { return id; }
    public String getUsername() { return username; }
    public String getPublicId() { return publicId; }
    public String getPasswordHash() { return passwordHash; }
    public boolean hasPassword() { return passwordHash != null; }
    public Boolean getUsernameGenerated() { return usernameGenerated; }
    public Integer getMemberLevel() { return memberLevel; }
    public boolean isSignupPending() { return Boolean.TRUE.equals(signupPending); }
    /** Whether verifying the email raises the member: a sign-up not finished, or a level lost by changing the email. */
    public boolean isLevelWaitingForEmail() { return isSignupPending() || Boolean.TRUE.equals(emailChangePending); }
    public Long getPoints() { return points; }
    public MemberStatus getStatus() { return status; }
    public Instant getWithdrawnAt() { return withdrawnAt; }
    public Instant getPurgedAt() { return purgedAt; }
    public Boolean getTotpEnabled() { return totpEnabled; }
    public String getTotpSecretEnc() { return totpSecretEnc; }
    public Long getTotpLastStep() { return totpLastStep; }
    public Long getGithubId() { return githubId; }
    public String getGithubLogin() { return githubLogin; }
    public boolean githubLinked() { return githubId != null; }
    public Integer getFailedLoginCount() { return failedLoginCount; }
    public Instant getLockedUntil() { return lockedUntil; }
    public Instant getLoginFailedSince() { return loginFailedSince; }
    public Instant getLastLoginAt() { return lastLoginAt; }
    public String getLastLoginIp() { return lastLoginIp; }
    public Instant getIdleNoticedAt() { return idleNoticedAt; }
    /** The last day the member came (signing in, or opening the site or the app while signed in); joining counts. */
    public Instant lastVisitAt() { return lastLoginAt == null || lastLoginAt.isBefore(createdAt) ? createdAt : lastLoginAt; }
    public Instant getTermsAgreedAt() { return termsAgreedAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }

    /** Turns OTP on with an encrypted secret ({@code OtpSecretCipher}); {@code step} is the code just checked. */
    public void enableTotp(String encryptedSecret, long step) {
        unlinkGithub();
        this.totpEnabled = true;
        this.totpSecretEnc = encryptedSecret;
        this.totpLastStep = step;
    }

    /** Turns OTP off and forgets the secret. */
    public void disableTotp() {
        this.totpEnabled = false;
        this.totpSecretEnc = null;
        this.totpLastStep = null;
    }

    /** Makes a GitHub account this administrator's second sign-in step instead of OTP (one or the other). */
    public void linkGithub(long id, String login) {
        disableTotp();
        this.githubId = id;
        this.githubLogin = login;
    }

    public void unlinkGithub() {
        this.githubId = null;
        this.githubLogin = null;
    }

    /** Remembers the step of an accepted code; the caller checked it is later than {@link #getTotpLastStep()}. */
    public void useTotpStep(long step) { this.totpLastStep = step; }

    /**
     * Sets the member level (V32); the caller checks it is within the levels in use. Whoever sets it (an administrator,
     * a verified email) ends the wait of a new sign-up.
     */
    public void changeMemberLevel(int memberLevel) {
        this.memberLevel = memberLevel;
        finishEmailWait();
    }

    /** A new sign-up starts on level 1 ({@code memberLevel}) and waits for its email to be verified. */
    public void awaitSignupVerification(int memberLevel) {
        this.memberLevel = memberLevel;
        this.signupPending = true;
    }

    /** A member who changed their email waits on level 1 ({@code memberLevel}) until the new one is verified. */
    public void awaitChangedEmail(int memberLevel) {
        this.memberLevel = memberLevel;
        this.emailChangePending = true;
    }

    /** The email was verified, or an administrator set the level: neither waits any longer, whatever happens later. */
    public void finishEmailWait() {
        this.signupPending = false;
        this.emailChangePending = false;
    }

    /** A username generated at SNS sign-up; the member may replace it once ({@link #changeGeneratedUsername}). */
    public static User withGeneratedUsername(String username) {
        var user = new User(username, null);
        user.usernameGenerated = true;
        return user;
    }

    /** Replaces the generated username; afterwards it is fixed like any other. */
    public void changeGeneratedUsername(String username) {
        if (!Boolean.TRUE.equals(usernameGenerated)) {
            throw new IllegalStateException("Only a generated username can be changed");
        }
        this.username = username;
        this.usernameGenerated = false;
    }
    /**
     * Records that the member agreed to the terms of service (at sign-up). The consent to collecting personal data is a
     * {@link UserConsent}.
     */
    public void agreeToTerms(Instant agreedAt) {
        this.termsAgreedAt = agreedAt;
    }

    public void setPoints(Long points) { this.points = points; }
    public void setStatus(MemberStatus status) { this.status = status; }
    public void setWithdrawnAt(Instant withdrawnAt) { this.withdrawnAt = withdrawnAt; }

    /**
     * Empties a withdrawn account for good ({@code MemberPurgeService}): the username becomes {@code alias}, and the
     * password, OTP, sign-in records, points and policy agreement times go. The row stays WITHDRAWN.
     */
    public void forget(String alias, Instant now) {
        this.username = alias;
        this.usernameGenerated = false;
        this.passwordHash = null;
        this.points = 0L;
        this.totpEnabled = false;
        this.totpSecretEnc = null;
        this.totpLastStep = null;
        unlinkGithub();
        this.failedLoginCount = 0;
        this.lockedUntil = null;
        this.loginFailedSince = null;
        this.lastLoginAt = null;
        this.lastLoginIp = null;
        this.idleNoticedAt = null;
        this.termsAgreedAt = null;
        this.purgedAt = now;
    }
    public void setLockedUntil(Instant lockedUntil) { this.lockedUntil = lockedUntil; }
    public void setLastLoginAt(Instant lastLoginAt) { this.lastLoginAt = lastLoginAt; }
}
