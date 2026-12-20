package com.javaboard.domain.audit;

import com.javaboard.domain.member.User;
import jakarta.persistence.*;
import java.time.Instant;

/**
 * What every audit table records: who ({@code user_id}, {@code null} for refused requests and once the member is
 * purged), which action ({@link AuditActionType}), from where (IP, User-Agent), a short detail (never secrets, request bodies,
 * query strings or setting values) and when. Each table adds what its purpose needs.
 */
@MappedSuperclass
public abstract class AuditLogEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    @Column(nullable = false, length = 60)
    private String action;

    @Column(name = "ip_address", length = 100)
    private String ipAddress;

    @Column(name = "user_agent", columnDefinition = "TEXT")
    private String userAgent;

    @Column(columnDefinition = "TEXT")
    private String detail;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected AuditLogEntry() {
    }

    protected AuditLogEntry(User user, AuditActionType action, AuditOrigin origin, String detail) {
        this.user = user;
        this.action = action.name();
        this.ipAddress = origin.ipAddress();
        this.userAgent = origin.userAgent();
        this.detail = detail;
    }

    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
    }

    public Long getId() { return id; }
    public User getUser() { return user; }
    public String getAction() { return action; }
    public String getIpAddress() { return ipAddress; }
    public String getUserAgent() { return userAgent; }
    public String getDetail() { return detail; }
    public Instant getCreatedAt() { return createdAt; }
}
