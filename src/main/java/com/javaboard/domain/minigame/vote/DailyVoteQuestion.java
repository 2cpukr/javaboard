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
 * A question kept for when no candidate of the members can be hung ({@code daily_vote_questions}, V184). Those not used yet
 * are hung in the order of their position. It changes only through the updates of its repository: an administrator puts them
 * in order while midnight may take one.
 */
@Entity
@Table(name = "daily_vote_questions",
        uniqueConstraints = @UniqueConstraint(name = "uk_daily_vote_questions_choices", columnNames = {"choice_a", "choice_b"}))
public class DailyVoteQuestion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "choice_a", nullable = false, length = 30)
    private String choiceA;

    @Column(name = "choice_b", nullable = false, length = 30)
    private String choiceB;

    @Column(name = "position", nullable = false)
    private int position;

    /** The day it was hung, or {@code null} while it waits. */
    @Column(name = "used_on")
    private LocalDate usedOn;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected DailyVoteQuestion() {
    }

    public DailyVoteQuestion(String choiceA, String choiceB, int position, LocalDate usedOn) {
        this.choiceA = choiceA;
        this.choiceB = choiceB;
        this.position = position;
        this.usedOn = usedOn;
    }

    @PrePersist
    protected void onCreate() {
        createdAt = Instant.now();
    }

    public Long getId() { return id; }

    public String getChoiceA() { return choiceA; }

    public String getChoiceB() { return choiceB; }

    public LocalDate getUsedOn() { return usedOn; }
}
