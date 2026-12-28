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

import java.time.Instant;

/**
 * A member's idea for a coming daily vote ({@code daily_vote_candidates}, V171). One that was picked or taken down stays
 * for a while and is then deleted ({@code DailyVotePicker.purge}); one that was not picked in its time stays as missed.
 * An administrator may hide any of them ({@link #isHidden}): only its member and administrators see it then.
 */
@Entity
@Table(name = "daily_vote_candidates")
public class DailyVoteCandidate {

    /** Waiting to be picked, hung as a day's vote, taken down, or not picked in the time it waited (미진행). */
    public enum Status {
        WAITING, PICKED, REMOVED, MISSED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "author_id", nullable = false)
    private Long authorId;

    @Column(name = "choice_a", nullable = false, length = 30)
    private String choiceA;

    @Column(name = "choice_b", nullable = false, length = 30)
    private String choiceB;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Status status = Status.WAITING;

    @Column(nullable = false)
    private int recommends;

    @Column(nullable = false)
    private int reports;

    /** How often its member changed it, so that what is pressed on an older look of it is told apart. */
    @Column(nullable = false)
    private int edits;

    /** Closed as secret (V176), whatever its status. */
    @Column(nullable = false)
    private boolean hidden;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "closed_at")
    private Instant closedAt;

    protected DailyVoteCandidate() {
    }

    public DailyVoteCandidate(Long authorId, String choiceA, String choiceB) {
        this.authorId = authorId;
        this.choiceA = choiceA;
        this.choiceB = choiceB;
    }

    @PrePersist
    protected void onCreate() {
        createdAt = Instant.now();
    }

    public void edit(String newA, String newB) {
        choiceA = newA;
        choiceB = newB;
        edits++;
    }

    /** Its member may change it while it waits and nobody has recommended or reported it. */
    public boolean isEditable() { return isWaiting() && !hidden && recommends == 0 && reports == 0; }

    public void recommended(int change) {
        recommends = Math.max(0, recommends + change);
    }

    /** One more report, whether or not the earlier ones still count. */
    public void reported() {
        reports++;
    }

    public void close(Status result) {
        status = result;
        closedAt = Instant.now();
    }

    public void hide(boolean secret) {
        hidden = secret;
    }

    public boolean isHidden() { return hidden; }

    /** Its member may delete it: it is not hung, and was not. */
    public boolean isDeletable() { return isWaiting() || status == Status.MISSED; }

    public boolean isWaiting() { return status == Status.WAITING; }

    public Long getId() { return id; }

    public Long getAuthorId() { return authorId; }

    public String getChoiceA() { return choiceA; }

    public String getChoiceB() { return choiceB; }

    public Status getStatus() { return status; }

    public int getRecommends() { return recommends; }

    public Instant getCreatedAt() { return createdAt; }

    public int getEdits() { return edits; }
}
