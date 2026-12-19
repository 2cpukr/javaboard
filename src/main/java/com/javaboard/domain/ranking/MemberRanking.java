package com.javaboard.domain.ranking;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** One member's place in a counted period ({@code member_rankings}, V76); ties share {@code rankNo}. */
@Entity
@Table(name = "member_rankings")
public class MemberRanking {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "period_id", nullable = false)
    private Long periodId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private RankingCategory category;

    @Column(name = "rank_no", nullable = false)
    private int rankNo;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(nullable = false)
    private long score;

    protected MemberRanking() {
    }

    public MemberRanking(Long periodId, RankingCategory category, int rankNo, Long userId, long score) {
        this.periodId = periodId;
        this.category = category;
        this.rankNo = rankNo;
        this.userId = userId;
        this.score = score;
    }

    public RankingCategory getCategory() { return category; }
    public int getRankNo() { return rankNo; }
    public Long getUserId() { return userId; }
    public long getScore() { return score; }
}
