package com.javaboard.domain.attendance;

import com.javaboard.domain.member.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDate;

/**
 * A member's attendance of one day ({@code attendance_checks}, V37) with the greeting typed and how its points were
 * made. A deleted greeting keeps the row (the day stays used) with {@link #getDeletedAt()} set.
 */
@Entity
@Table(name = "attendance_checks")
public class AttendanceCheck {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "check_date", nullable = false)
    private LocalDate checkDate;

    @Column(nullable = false, length = 200)
    private String greeting;

    @Column(name = "typed_length", nullable = false)
    private int typedLength;

    @Column(name = "drawn_length", nullable = false)
    private int drawnLength;

    @Column(name = "random_points", nullable = false)
    private int randomPoints;

    @Column(nullable = false)
    private int multiplier;

    @Column(name = "arrival_rank", nullable = false)
    private int arrivalRank;

    @Column(name = "arrival_bonus", nullable = false)
    private int arrivalBonus;

    @Column(name = "streak_days", nullable = false)
    private int streakDays;

    @Column(name = "streak_bonus", nullable = false)
    private int streakBonus;

    @Column(nullable = false)
    private int points;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "rps_hand", length = 10)
    private RpsHand rpsHand;

    @Enumerated(EnumType.STRING)
    @Column(name = "rps_server", length = 10)
    private RpsHand rpsServer;

    @Enumerated(EnumType.STRING)
    @Column(name = "rps_result", length = 10)
    private RpsResult rpsResult;

    @Column(name = "ip_hash", length = 64)
    private String ipHash;

    protected AttendanceCheck() {
    }

    public AttendanceCheck(User user, LocalDate checkDate, String greeting, AttendancePoints points) {
        this.user = user;
        this.checkDate = checkDate;
        this.greeting = greeting;
        this.typedLength = points.typedLength();
        this.drawnLength = points.drawnLength();
        this.randomPoints = points.randomPoints();
        this.multiplier = points.multiplier();
        this.arrivalRank = points.arrivalRank();
        this.arrivalBonus = points.arrivalBonus();
        this.streakDays = points.streakDays();
        this.streakBonus = points.streakBonus();
        this.points = points.total();
    }

    /** Records the rock-paper-scissors round of this attendance (before it is saved). */
    public void played(RpsHand hand, RpsHand server) {
        this.rpsHand = hand;
        this.rpsServer = server;
        this.rpsResult = hand.against(server);
    }

    /** Keeps the day's address hash for one attendance per address a day (cleared the next day). */
    public void fromAddress(String ipHash) {
        this.ipHash = ipHash;
    }

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public Long getId() { return id; }
    public User getUser() { return user; }
    public LocalDate getCheckDate() { return checkDate; }
    public String getGreeting() { return greeting; }
    public int getTypedLength() { return typedLength; }
    public int getDrawnLength() { return drawnLength; }
    public int getRandomPoints() { return randomPoints; }
    public int getMultiplier() { return multiplier; }
    public int getArrivalRank() { return arrivalRank; }
    public int getArrivalBonus() { return arrivalBonus; }
    public int getStreakDays() { return streakDays; }
    public int getStreakBonus() { return streakBonus; }
    public int getPoints() { return points; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getDeletedAt() { return deletedAt; }
    public RpsHand getRpsHand() { return rpsHand; }
    public RpsHand getRpsServer() { return rpsServer; }
    public RpsResult getRpsResult() { return rpsResult; }

    public boolean isDeleted() {
        return deletedAt != null;
    }

    public void delete(Instant now) {
        this.deletedAt = now;
    }
}
