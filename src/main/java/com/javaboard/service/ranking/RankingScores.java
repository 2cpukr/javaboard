package com.javaboard.service.ranking;

import com.javaboard.domain.member.MemberStatus;
import com.javaboard.domain.point.PointEntryType;
import com.javaboard.domain.point.PointReason;
import com.javaboard.domain.ranking.RankingCategory;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;

/**
 * The scores of one period, highest first (user id, score), for the member rankings. Points: what members earned in
 * the period (earned, given by administrators, less what was taken back when they deleted their posts and comments;
 * spending and expiry do not count). Posts and comments: those written in the period that are not secret (a comment
 * also not on a secret post) and, for comments, not deleted; every board counts, members-only ones too. Administrators
 * and withdrawn members are left out. One grouped query each, run once a period ends.
 */
@Component
class RankingScores {

    /** Rows read per category: enough for {@link RankingSettings#MAX_SIZE} places and the ties after them. */
    static final int ROWS = RankingSettings.MAX_SIZE * 3;

    private static final String MEMBER = " and u.status <> :withdrawn"
            + " and not exists (select a.id from AdminUser a where a.user = u and a.isActive = true)";

    private final EntityManager entityManager;

    RankingScores(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    List<Object[]> of(RankingCategory category, Instant from, Instant to) {
        var query = entityManager.createQuery(switch (category) {
            case POINTS -> "select u.id, sum(h.deltaPoints) from PointHistory h join h.user u "
                    + "where h.createdAt >= :from and h.createdAt < :to and h.entryType in :kinds"
                    + " and (h.refAction is null or h.refAction <> :gift)" + MEMBER
                    + " group by u.id having sum(h.deltaPoints) > 0 order by sum(h.deltaPoints) desc, u.id";
            case ARTICLES -> "select u.id, count(a) from Article a join a.author u "
                    + "where a.createdAt >= :from and a.createdAt < :to and a.secret = false" + MEMBER
                    + " group by u.id order by count(a) desc, u.id";
            case COMMENTS -> "select u.id, count(c) from ArticleComment c join c.author u join c.article a "
                    + "where c.createdAt >= :from and c.createdAt < :to and c.deleted = false and c.secret = false "
                    + "and a.secret = false" + MEMBER + " group by u.id order by count(c) desc, u.id";
        }, Object[].class);
        query.setParameter("from", from).setParameter("to", to).setParameter("withdrawn", MemberStatus.WITHDRAWN);
        if (category == RankingCategory.POINTS) {
            query.setParameter("kinds", List.of(PointEntryType.EARN.name(), PointEntryType.ADJUST.name(),
                    PointEntryType.CANCEL.name()));
            // A gift from another member is not earned; counting it would let members push one another up.
            query.setParameter("gift", PointReason.GIFT_RECEIVE.name());
        }
        return query.setMaxResults(ROWS).getResultList();
    }
}
