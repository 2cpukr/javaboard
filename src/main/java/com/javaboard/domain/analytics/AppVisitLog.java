package com.javaboard.domain.analytics;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.LocalDate;

/**
 * That someone used the app of one platform on one day (V167 {@code app_visit_logs}), only so that they count once: the
 * hashed key of {@code VisitorIdentity}, removed after two days.
 */
@Entity
@Table(name = "app_visit_logs", uniqueConstraints =
        @UniqueConstraint(name = "uk_app_visit_logs", columnNames = {"visit_date", "platform", "visitor_key"}))
public class AppVisitLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "visit_date", nullable = false, updatable = false)
    private LocalDate visitDate;

    @Column(name = "platform", nullable = false, updatable = false, length = 20)
    private String platform;

    @Column(name = "visitor_key", nullable = false, updatable = false, length = 64)
    private String visitorKey;

    protected AppVisitLog() {
    }

    public AppVisitLog(LocalDate visitDate, String platform, String visitorKey) {
        this.visitDate = visitDate;
        this.platform = platform;
        this.visitorKey = visitorKey;
    }

    public Long getId() { return id; }
    public LocalDate getVisitDate() { return visitDate; }
    public String getPlatform() { return platform; }
    public String getVisitorKey() { return visitorKey; }
}
