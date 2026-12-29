package com.javaboard.domain.minigame.vote;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.time.LocalDate;

/**
 * A day's vote and its counts ({@code daily_votes}, V171; the day in the storage time zone). It comes from a member's
 * candidate or from the questions kept in stock. Who voted is not here (see {@link DailyVoteBallot}).
 */
@Entity
@Table(name = "daily_votes", uniqueConstraints = @UniqueConstraint(name = "uk_daily_votes_date", columnNames = "vote_date"))
public class DailyVote {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "vote_date", nullable = false)
    private LocalDate voteDate;

    @Column(name = "choice_a", nullable = false, length = 30)
    private String choiceA;

    @Column(name = "choice_b", nullable = false, length = 30)
    private String choiceB;

    @Column(name = "votes_a", nullable = false)
    private int votesA;

    @Column(name = "votes_b", nullable = false)
    private int votesB;

    /** The member's candidate it came from, while that row is kept; {@code null} for a question from the stock. */
    @Column(name = "candidate_id")
    private Long candidateId;

    /** Which question of the stock it is, counted on from the first (1), or {@code null}. */
    @Column(name = "stock_no")
    private Integer stockNo;

    /** Closed as secret with its candidate (V176), and kept so when that row is gone: its words are not shown again. */
    @Column(nullable = false)
    private boolean hidden;

    /** Its days are over and who chose what is deleted (V182): it does not come back when the days are made longer. */
    @Column(nullable = false)
    private boolean ended;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected DailyVote() {
    }

    private DailyVote(LocalDate voteDate, String choiceA, String choiceB, Long candidateId, Integer stockNo) {
        this.voteDate = voteDate;
        this.choiceA = choiceA;
        this.choiceB = choiceB;
        this.candidateId = candidateId;
        this.stockNo = stockNo;
    }

    public static DailyVote of(LocalDate day, DailyVoteCandidate candidate) {
        return new DailyVote(day, candidate.getChoiceA(), candidate.getChoiceB(), candidate.getId(), null);
    }

    public static DailyVote ofStock(LocalDate day, String choiceA, String choiceB, Integer stockNo) {
        return new DailyVote(day, choiceA, choiceB, null, stockNo);
    }

    @PrePersist
    protected void onCreate() {
        createdAt = Instant.now();
    }

    public Long getId() { return id; }

    public LocalDate getVoteDate() { return voteDate; }

    public String getChoiceA() { return choiceA; }

    public String getChoiceB() { return choiceB; }

    public int getVotesA() { return votesA; }

    public int getVotesB() { return votesB; }

    public Long getCandidateId() { return candidateId; }

    public boolean isHidden() { return hidden; }

    public boolean isEnded() { return ended; }

    public Integer getStockNo() { return stockNo; }
}
