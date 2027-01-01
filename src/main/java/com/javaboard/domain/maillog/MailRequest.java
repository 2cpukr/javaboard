package com.javaboard.domain.maillog;

import com.javaboard.domain.mail.MailFailure;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * One request for a verification, 본인 확인, username or password reset mail (V122 {@code mail_request_logs}): its
 * kind and result, why it failed (our mail server's answer: a {@link MailFailure} and the SMTP reply code, never the
 * reply text), how many tries it took, the member if one matched, the request's IP and the SHA-256 of the typed
 * address ({@code emailHash}, so attempts for an address are counted without keeping it; its domain only of a mail that did not arrive). No link, code or mail body.
 * The result changes as the mail queue sends it ({@code MailRequestRepository.delivered}).
 */
@Entity
@Table(name = "mail_request_logs")
public class MailRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, updatable = false, length = 20)
    private MailRequestKind kind;

    @Enumerated(EnumType.STRING)
    @Column(name = "result", nullable = false, length = 20)
    private MailRequestResult result;

    @Enumerated(EnumType.STRING)
    @Column(name = "failure", length = 20)
    private MailFailure failure;

    @Column(name = "reply_code")
    private Integer replyCode;

    @Column(name = "attempts", nullable = false)
    private int attempts;

    @Column(name = "user_id", updatable = false)
    private Long userId;

    @Column(name = "email_hash", updatable = false, length = 64)
    private String emailHash;

    /** Of a mail that came back or could not be sent only (사용자 결정 2027-01-01). */
    @Column(name = "email_domain", length = 100)
    private String emailDomain;

    @Column(name = "ip_address", updatable = false, length = 100)
    private String ipAddress;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at")
    private Instant updatedAt;

    protected MailRequest() {
    }

    public MailRequest(MailRequestKind kind, MailRequestResult result, Long userId, String emailHash, String ipAddress) {
        this.kind = kind;
        this.result = result;
        this.userId = userId;
        this.emailHash = emailHash;
        this.ipAddress = ipAddress;
    }

    @PrePersist
    protected void onCreate() {
        // Milliseconds, as the mail queue carries it back to find the row (MailTrack.at).
        createdAt = Instant.now().truncatedTo(ChronoUnit.MILLIS);
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }

    public Long getId() { return id; }
    public MailRequestKind getKind() { return kind; }
    public MailRequestResult getResult() { return result; }
    public MailFailure getFailure() { return failure; }
    public Integer getReplyCode() { return replyCode; }
    public int getAttempts() { return attempts; }
    public Long getUserId() { return userId; }
    public String getEmailHash() { return emailHash; }
    public String getEmailDomain() { return emailDomain; }
    public String getIpAddress() { return ipAddress; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
