package com.javaboard.domain.minigame.vote;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;

/**
 * A member recommended or reported a candidate ({@code daily_vote_marks}, V171): once each, the ids in the order they
 * came (the first recommenders of a picked one get points). Deleted when no longer needed.
 */
@Entity
@Table(name = "daily_vote_marks", uniqueConstraints =
        @UniqueConstraint(name = "uk_daily_vote_marks", columnNames = {"candidate_id", "user_id", "kind"}))
public class DailyVoteMark {

    public enum Kind {
        RECOMMEND, REPORT
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "candidate_id", nullable = false)
    private Long candidateId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Kind kind;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected DailyVoteMark() {
    }

    public DailyVoteMark(Long candidateId, Long userId, Kind kind) {
        this.candidateId = candidateId;
        this.userId = userId;
        this.kind = kind;
    }

    @PrePersist
    protected void onCreate() {
        createdAt = Instant.now();
    }

    public Long getId() { return id; }
}
