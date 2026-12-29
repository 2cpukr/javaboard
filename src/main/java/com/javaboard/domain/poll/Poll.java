package com.javaboard.domain.poll;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * A post's poll (V20 {@code polls}), at most one per post. Members vote from {@code startsAt} until {@code endsAt}.
 * What may change depends on its state ({@code PollService}): everything until the first vote, then only the end,
 * nothing after it ended.
 */
@Entity
@Table(name = "polls", uniqueConstraints =
        @UniqueConstraint(name = "uk_polls_article", columnNames = "article_id"))
public class Poll {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "article_id", nullable = false, updatable = false)
    private Long articleId;

    /** The post's board (V25), part of the reference to the post, whose table is partitioned by board on PostgreSQL. */
    @Column(name = "board_id", nullable = false, updatable = false)
    private Long boardId;

    @Column(nullable = false, length = 100)
    private String title;

    @Column(name = "starts_at", nullable = false)
    private Instant startsAt;

    @Column(name = "ends_at", nullable = false)
    private Instant endsAt;

    @Column(name = "max_choices", nullable = false)
    private Integer maxChoices;

    @Enumerated(EnumType.STRING)
    @Column(name = "result_visibility", nullable = false, length = 20)
    private PollResultVisibility resultVisibility;

    @OneToMany(mappedBy = "poll", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position")
    private List<PollOption> options = new ArrayList<>();

    /** Whether the close was notified (V93); moving the end sets it back. */
    @Column(name = "close_noticed", nullable = false)
    private Boolean closeNoticed = false;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Poll() {
    }

    public Poll(Long boardId, Long articleId, PollSettings settings) {
        this.boardId = boardId;
        this.articleId = articleId;
        change(settings);
    }

    @PrePersist
    protected void onCreate() {
        updatedAt = Instant.now();
        if (createdAt == null) {
            createdAt = updatedAt;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }

    /** This is the poll of a copied or moved post: made when that one was. */
    public void copiedFrom(Poll source) {
        createdAt = source.createdAt;
    }

    /** Everything but the options, which {@link #clearOptions} and {@link #addOptions} set. */
    public void change(PollSettings settings) {
        this.title = settings.title();
        this.startsAt = settings.startsAt();
        this.endsAt = settings.endsAt();
        this.maxChoices = settings.maxChoices();
        this.resultVisibility = settings.resultVisibility();
        this.closeNoticed = false;
    }

    /** Drops every option; the caller flushes before {@link #addOptions}, so new positions do not clash. */
    public void clearOptions() {
        options.clear();
    }

    public void addOptions(List<String> labels) {
        for (var label : labels) {
            options.add(new PollOption(this, options.size(), label));
        }
    }

    public void moveEnd(Instant endsAt) {
        this.endsAt = endsAt;
        this.closeNoticed = false;
    }

    /** The close was notified (by the close job, or right away when the author closed it). */
    public void markCloseNoticed() {
        this.closeNoticed = true;
    }

    public boolean hasStarted(Instant now) {
        return !now.isBefore(startsAt);
    }

    public boolean isClosed(Instant now) {
        return !now.isBefore(endsAt);
    }

    public boolean isOpen(Instant now) {
        return hasStarted(now) && !isClosed(now);
    }

    public Long getId() { return id; }
    public Long getArticleId() { return articleId; }
    public Long getBoardId() { return boardId; }
    public String getTitle() { return title; }
    public Instant getStartsAt() { return startsAt; }
    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getEndsAt() { return endsAt; }
    public int getMaxChoices() { return maxChoices; }
    public PollResultVisibility getResultVisibility() { return resultVisibility; }
    public List<PollOption> getOptions() { return options; }
    public boolean isCloseNoticed() { return Boolean.TRUE.equals(closeNoticed); }
}
