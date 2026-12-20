package com.javaboard.domain.attendance;

import com.javaboard.domain.member.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.time.LocalDate;

/**
 * A member's attendance of one day ({@code attendance_checks}, V37, game columns V95) with the game played, the greeting typed and how its points were
 * made. A deleted greeting keeps the row (the day stays used) with {@link #getDeletedAt()} set.
 */
@Entity
// The migrations' unique keys (V37, V65), named the same, so the schema tests build has them too: attending relies on
// them to refuse a second check of the day from two requests at once (AttendanceService).
@Table(name = "attendance_checks", uniqueConstraints = {
        @UniqueConstraint(name = "uq_attendance_checks_user_date", columnNames = {"user_id", "check_date"}),
        @UniqueConstraint(name = "uq_attendance_checks_date_rank", columnNames = {"check_date", "arrival_rank"}),
        @UniqueConstraint(name = "uq_attendance_checks_date_ip", columnNames = {"check_date", "ip_hash"})})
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

    /** The attendance game played ({@code AttendanceGame.key()}). */
    @Column(nullable = false, length = 40)
    private String game;

    /** The game's own short result (e.g. the hands of rock-paper-scissors), or null. */
    @Column(name = "game_result", length = 100)
    private String gameResult;

    @Column(name = "ip_hash", length = 64)
    private String ipHash;

    protected AttendanceCheck() {
    }

    public AttendanceCheck(User user, LocalDate checkDate, String game, String greeting, AttendancePoints points) {
        this.user = user;
        this.game = game;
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

    /** Keeps the game's result of this attendance (before it is saved). */
    public void result(String gameResult) {
        this.gameResult = gameResult;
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
    public String getGame() { return game; }
    public String getGameResult() { return gameResult; }

    public boolean isDeleted() {
        return deletedAt != null;
    }

    public void delete(Instant now) {
        this.deletedAt = now;
    }
}
