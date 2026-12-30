package com.javaboard.domain.giveaway;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;

/**
 * A member's application to a giveaway (V77 {@code giveaway_entries}): once per member (UNIQUE giveaway+member),
 * deleted when withdrawn, marked {@code winner} by the draw. Never shown by name except a winner's and, on a ladder,
 * the entrant's at the lane they chose.
 */
@Entity
@Table(name = "giveaway_entries", uniqueConstraints =
        @UniqueConstraint(name = "uk_giveaway_entries_member", columnNames = {"giveaway_id", "user_id"}))
public class GiveawayEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "giveaway_id", nullable = false, updatable = false)
    private Long giveawayId;

    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    @Column(nullable = false)
    private Boolean winner = false;

    /** What the entrant paid when applying (V194, first come), given back should the application or the giveaway be called off. */
    @Column(name = "paid_points", nullable = false)
    private Long paidPoints = 0L;

    /** On a ladder (V79): the lane (0-based) the entrant chose when applying, and once drawn the result it ends at. */
    @Column(name = "ladder_lane")
    private Integer ladderLane;

    @Column(name = "ladder_result")
    private Integer ladderResult;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected GiveawayEntry() {
    }

    public GiveawayEntry(Long giveawayId, Long userId) {
        this.giveawayId = giveawayId;
        this.userId = userId;
    }

    @PrePersist
    protected void onCreate() {
        createdAt = Instant.now();
    }

    public void paid(long points) {
        paidPoints = points;
    }

    public void win() {
        winner = true;
    }

    /** The lane the entrant starts from, or {@code null} when it went to another while they were blocked. */
    public void startAt(Integer lane) {
        ladderLane = lane;
    }

    /** Where the entrant starts on the drawn ladder and which result they reach. */
    public void ladder(Integer lane, Integer result) {
        ladderLane = lane;
        ladderResult = result;
    }

    public Long getId() { return id; }
    public Long getGiveawayId() { return giveawayId; }
    public Long getUserId() { return userId; }
    public boolean isWinner() { return Boolean.TRUE.equals(winner); }
    public Instant getCreatedAt() { return createdAt; }
    public long getPaidPoints() { return paidPoints; }
    public Integer getLadderLane() { return ladderLane; }
    public Integer getLadderResult() { return ladderResult; }
}
