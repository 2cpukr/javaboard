package com.javaboard.domain.poll;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * A member's vote on a poll (V20 {@code poll_votes}): once per member and poll (UNIQUE {@code poll_id}+{@code user_id}),
 * with the chosen options in {@code poll_vote_options}. Never changed.
 */
@Entity
@Table(name = "poll_votes", uniqueConstraints =
        @UniqueConstraint(name = "uk_poll_votes_member", columnNames = {"poll_id", "user_id"}))
public class PollVote {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "poll_id", nullable = false, updatable = false)
    private Long pollId;

    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    @ElementCollection
    @CollectionTable(name = "poll_vote_options", joinColumns = @JoinColumn(name = "vote_id"))
    @Column(name = "option_id", nullable = false)
    private Set<Long> optionIds = new LinkedHashSet<>();

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected PollVote() {
    }

    public PollVote(Long pollId, Long userId, Set<Long> optionIds) {
        this.pollId = pollId;
        this.userId = userId;
        this.optionIds = new LinkedHashSet<>(optionIds);
    }

    @PrePersist
    protected void onCreate() {
        createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public Long getPollId() { return pollId; }
    public Long getUserId() { return userId; }
    public Set<Long> getOptionIds() { return optionIds; }
}
