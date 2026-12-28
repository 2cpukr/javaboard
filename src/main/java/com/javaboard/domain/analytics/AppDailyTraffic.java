package com.javaboard.domain.analytics;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.LocalDate;

/** What the app of one platform asked for on one day (V166 {@code app_daily_traffic}); counts are only ever added to. */
@Entity
@Table(name = "app_daily_traffic", uniqueConstraints =
        @UniqueConstraint(name = "uk_app_daily_traffic", columnNames = {"stat_date", "platform"}))
public class AppDailyTraffic {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "stat_date", nullable = false, updatable = false)
    private LocalDate statDate;

    /** The id of the platform ({@code android}, {@code ios}). */
    @Column(name = "platform", nullable = false, updatable = false, length = 20)
    private String platform;

    @Column(name = "request_count", nullable = false)
    private Long requestCount;

    @Column(name = "sent_bytes", nullable = false)
    private Long sentBytes;

    /** The people who used it that day, each once (V167). */
    @Column(name = "visitor_count", nullable = false)
    private Long visitorCount;

    protected AppDailyTraffic() {
    }

    public AppDailyTraffic(LocalDate statDate, String platform, long requestCount, long sentBytes, long visitorCount) {
        this.statDate = statDate;
        this.platform = platform;
        this.requestCount = requestCount;
        this.sentBytes = sentBytes;
        this.visitorCount = visitorCount;
    }

    public Long getId() { return id; }
    public LocalDate getStatDate() { return statDate; }
    public String getPlatform() { return platform; }
    public long getRequestCount() { return requestCount; }
    public long getSentBytes() { return sentBytes; }
    public long getVisitorCount() { return visitorCount; }
}
