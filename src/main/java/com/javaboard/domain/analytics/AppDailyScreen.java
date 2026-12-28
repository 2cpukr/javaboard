package com.javaboard.domain.analytics;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.LocalDate;

/** How often one screen of the app of one platform was opened on one day (V167 {@code app_daily_screens}). */
@Entity
@Table(name = "app_daily_screens", uniqueConstraints =
        @UniqueConstraint(name = "uk_app_daily_screens", columnNames = {"stat_date", "platform", "screen"}))
public class AppDailyScreen {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "stat_date", nullable = false, updatable = false)
    private LocalDate statDate;

    /** The id of the platform ({@code android}, {@code ios}). */
    @Column(name = "platform", nullable = false, updatable = false, length = 20)
    private String platform;

    /** The name of the {@code AppScreen}. */
    @Column(name = "screen", nullable = false, updatable = false, length = 30)
    private String screen;

    @Column(name = "view_count", nullable = false)
    private Long viewCount;

    protected AppDailyScreen() {
    }

    public AppDailyScreen(LocalDate statDate, String platform, String screen, long viewCount) {
        this.statDate = statDate;
        this.platform = platform;
        this.screen = screen;
        this.viewCount = viewCount;
    }

    public Long getId() { return id; }
    public LocalDate getStatDate() { return statDate; }
    public String getPlatform() { return platform; }
    public String getScreen() { return screen; }
    public long getViewCount() { return viewCount; }
}
