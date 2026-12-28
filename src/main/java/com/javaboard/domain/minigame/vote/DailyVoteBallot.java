package com.javaboard.domain.minigame.vote;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/**
 * What a member chose in today's vote ({@code daily_vote_ballots}, V171), to let them vote once and show them their own
 * choice. Deleted once the day is over, so only the counts stay.
 */
@Entity
@Table(name = "daily_vote_ballots", uniqueConstraints =
        @UniqueConstraint(name = "uk_daily_vote_ballots", columnNames = {"vote_id", "user_id"}))
public class DailyVoteBallot {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "vote_id", nullable = false)
    private Long voteId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private VoteChoice choice;

    protected DailyVoteBallot() {
    }

    public DailyVoteBallot(Long voteId, Long userId, VoteChoice choice) {
        this.voteId = voteId;
        this.userId = userId;
        this.choice = choice;
    }

    public Long getId() { return id; }

    public VoteChoice getChoice() { return choice; }
}
