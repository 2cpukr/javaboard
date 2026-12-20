package com.javaboard.domain.analytics;

import com.javaboard.domain.member.User;
import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(
    name = "visit_logs",
    uniqueConstraints = @UniqueConstraint(name = "uq_visit_logs_date_visitor", columnNames = {"visit_date", "visitor_key"})
)
public class VisitLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "visit_date", nullable = false)
    private LocalDate visitDate;

    @Column(name = "visitor_key", nullable = false, length = 128)
    private String visitorKey;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private User user;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected VisitLog() {
    }

    public VisitLog(LocalDate visitDate, String visitorKey, User user) {
        this.visitDate = visitDate;
        this.visitorKey = visitorKey;
        this.user = user;
    }

    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
    }

    public Long getId() { return id; }
    public LocalDate getVisitDate() { return visitDate; }
    public String getVisitorKey() { return visitorKey; }
    public User getUser() { return user; }
    public Instant getCreatedAt() { return createdAt; }
}
