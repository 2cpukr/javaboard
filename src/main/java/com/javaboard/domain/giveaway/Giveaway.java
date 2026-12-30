package com.javaboard.domain.giveaway;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;

/**
 * A post's giveaway (V77 {@code giveaways}), at most one per post. Its rules may change for a while and until
 * the first application ({@code GiveawayService}); then only its status
 * moves on: OPEN, then DRAWN (winners picked) or CANCELED (before the draw: by its
 * author, or at the draw when nobody offers it any more).
 */
@Entity
@Table(name = "giveaways", uniqueConstraints =
        @UniqueConstraint(name = "uk_giveaways_article", columnNames = "article_id"))
public class Giveaway {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "article_id", nullable = false, updatable = false)
    private Long articleId;

    /** The post's board, part of the reference to the post (articles are partitioned by board on PostgreSQL). */
    @Column(name = "board_id", nullable = false, updatable = false)
    private Long boardId;

    @Column(name = "author_id", nullable = false, updatable = false)
    private Long authorId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private GiveawayMethod method;

    @Column(nullable = false)
    private Integer winners;

    @Column(name = "starts_at", nullable = false)
    private Instant startsAt;

    @Column(name = "ends_at", nullable = false)
    private Instant endsAt;

    @Column(name = "cost_points", nullable = false)
    private Long costPoints;

    @Column(name = "loser_fee", nullable = false)
    private Long loserFee;

    @Column(name = "min_join_days")
    private Integer minJoinDays;

    @Column(name = "min_points")
    private Long minPoints;

    @Column(name = "min_articles")
    private Integer minArticles;

    @Column(name = "min_comments")
    private Integer minComments;

    /** A ladder's results, one per line (V79); {@code null} for the other ways. */
    @Column(name = "ladder_results")
    private String ladderResults;

    /** A drawn ladder's rungs ({@link Ladder#text()}). */
    @Column(name = "ladder_rungs")
    private String ladderRungs;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private GiveawayStatus status;

    @Column(name = "drawn_at")
    private Instant drawnAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Giveaway() {
    }

    public Giveaway(Long boardId, Long articleId, Long authorId, GiveawayRules rules) {
        this.boardId = boardId;
        this.articleId = articleId;
        this.authorId = authorId;
        this.status = GiveawayStatus.OPEN;
        change(rules);
    }

    /** Other rules, while nobody applied yet ({@code GiveawayService}). */
    public void change(GiveawayRules rules) {
        this.method = rules.method();
        this.winners = rules.winners();
        this.startsAt = rules.startsAt();
        this.endsAt = rules.endsAt();
        this.costPoints = rules.costPoints();
        this.loserFee = rules.loserFee();
        this.minJoinDays = rules.minJoinDays();
        this.minPoints = rules.minPoints();
        this.minArticles = rules.minArticles();
        this.minComments = rules.minComments();
        this.ladderResults = rules.ladderResults();
    }

    /** The same giveaway on a post moved to another board: same rules, status and draw. */
    public Giveaway movedTo(Long boardId, Long articleId) {
        var moved = new Giveaway(boardId, articleId, authorId, new GiveawayRules(method, winners, startsAt, endsAt,
                costPoints, loserFee, minJoinDays, minPoints, minArticles, minComments, ladderResults));
        moved.status = status;
        moved.ladderRungs = ladderRungs;
        moved.drawnAt = drawnAt;
        moved.createdAt = createdAt;
        return moved;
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

    public void drawn(Instant now) {
        status = GiveawayStatus.DRAWN;
        drawnAt = now;
    }

    /** Keeps a ladder's drawn rungs. */
    public void ladderDrawn(Ladder ladder) {
        ladderRungs = ladder.text();
    }

    /** A ladder's results in lane order (empty for the other ways). */
    public java.util.List<String> ladderResultList() {
        return ladderResults == null ? java.util.List.of() : ladderResults.lines().toList();
    }

    /** A drawn ladder, or {@code null} before the draw and for the other ways. */
    public Ladder ladder() {
        return ladderRungs == null ? null : Ladder.parse(ladderResultList().size(), ladderRungs);
    }

    public void cancel() {
        status = GiveawayStatus.CANCELED;
    }

    /** Taking applications: open, started and not ended. */
    public boolean takesApplications(Instant now) {
        return status == GiveawayStatus.OPEN && !now.isBefore(startsAt) && now.isBefore(endsAt);
    }

    public Long getId() { return id; }
    public Long getArticleId() { return articleId; }
    public Long getBoardId() { return boardId; }
    public Long getAuthorId() { return authorId; }
    public GiveawayMethod getMethod() { return method; }
    public int getWinners() { return winners; }
    public Instant getStartsAt() { return startsAt; }
    public Instant getEndsAt() { return endsAt; }
    public long getCostPoints() { return costPoints; }
    /** What each applicant who did not win pays: nothing where the first to come win (user decision 2026-12-30). */
    public long getLoserFee() { return method == GiveawayMethod.FIRST_COME ? 0 : loserFee; }
    public Integer getMinJoinDays() { return minJoinDays; }
    public Long getMinPoints() { return minPoints; }
    public Integer getMinArticles() { return minArticles; }
    public Integer getMinComments() { return minComments; }
    public String getLadderResults() { return ladderResults; }
    public Instant getCreatedAt() { return createdAt; }
    public GiveawayStatus getStatus() { return status; }
    public Instant getDrawnAt() { return drawnAt; }
}
