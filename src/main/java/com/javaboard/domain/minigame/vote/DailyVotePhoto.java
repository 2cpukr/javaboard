package com.javaboard.domain.minigame.vote;

import com.javaboard.domain.attachment.StoredFile;
import com.javaboard.domain.attachment.StoredPicture;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/**
 * The photo of one side of a daily vote ({@code daily_vote_photos}, V174, V180, V185): of a member's candidate, also while that is hung, of
 * a kept question, or of a vote whose question came from there (a copy). It goes with the candidate or the question, or once the
 * vote is over.
 */
@Entity
@Table(name = "daily_vote_photos", uniqueConstraints = {
        @UniqueConstraint(name = "uk_daily_vote_photos_candidate", columnNames = {"candidate_id", "side"}),
        @UniqueConstraint(name = "uk_daily_vote_photos_vote", columnNames = {"vote_id", "side"}),
        @UniqueConstraint(name = "uk_daily_vote_photos_question", columnNames = {"question_id", "side"}),
        @UniqueConstraint(name = "uk_daily_vote_photos_stored", columnNames = "stored_name")})
public class DailyVotePhoto extends StoredPicture {

    @Column(name = "candidate_id", updatable = false)
    private Long candidateId;

    @Column(name = "vote_id", updatable = false)
    private Long voteId;

    @Column(name = "question_id", updatable = false)
    private Long questionId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 10)
    private VoteChoice side;

    /** Put up by the candidate's member, who gets more points for it; false: added by an administrator. */
    @Column(name = "by_author", nullable = false, updatable = false)
    private Boolean byAuthor;

    protected DailyVotePhoto() {
    }

    private DailyVotePhoto(Long candidateId, Long voteId, Long questionId, VoteChoice side, boolean byAuthor, StoredFile file) {
        super(file);
        this.candidateId = candidateId;
        this.voteId = voteId;
        this.questionId = questionId;
        this.side = side;
        this.byAuthor = byAuthor;
    }

    /** {@code file} is a stored image whose type and size are known. */
    public static DailyVotePhoto ofCandidate(Long candidateId, VoteChoice side, boolean byAuthor, StoredFile file) {
        return new DailyVotePhoto(candidateId, null, null, side, byAuthor, file);
    }

    public static DailyVotePhoto ofStockVote(Long voteId, VoteChoice side, StoredFile file) {
        return new DailyVotePhoto(null, voteId, null, side, false, file);
    }

    public static DailyVotePhoto ofQuestion(Long questionId, VoteChoice side, StoredFile file) {
        return new DailyVotePhoto(null, null, questionId, side, false, file);
    }

    public Long getCandidateId() { return candidateId; }

    public Long getVoteId() { return voteId; }

    public Long getQuestionId() { return questionId; }

    public VoteChoice getSide() { return side; }

    public boolean isByAuthor() { return Boolean.TRUE.equals(byAuthor); }
}
