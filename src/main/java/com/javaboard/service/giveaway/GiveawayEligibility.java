package com.javaboard.service.giveaway;

import com.javaboard.domain.giveaway.Giveaway;
import com.javaboard.service.point.PointQueryService;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The author's conditions for applying to a giveaway: days since joining, points held, posts and comments written (on
 * any board; deleted comments do not count). Only the conditions the author set are checked, one query each, and only
 * when a member applies. Also: a giveaway that charges winners needs the member to hold that many points now.
 */
@Component
public class GiveawayEligibility {

    private final EntityManager entityManager;
    private final PointQueryService points;

    public GiveawayEligibility(EntityManager entityManager, PointQueryService points) {
        this.entityManager = entityManager;
        this.points = points;
    }

    /** The conditions as the post shows them, e.g. "가입 30일 이상". */
    public static List<String> describe(Giveaway giveaway) {
        var lines = new ArrayList<String>();
        if (giveaway.getMinJoinDays() != null) {
            lines.add("가입 " + giveaway.getMinJoinDays() + "일 이상");
        }
        if (giveaway.getMinPoints() != null) {
            lines.add("포인트 " + giveaway.getMinPoints() + "점 이상");
        }
        if (giveaway.getMinArticles() != null) {
            lines.add("게시글 " + giveaway.getMinArticles() + "개 이상");
        }
        if (giveaway.getMinComments() != null) {
            lines.add("댓글 " + giveaway.getMinComments() + "개 이상");
        }
        return lines;
    }

    /** Why the member may not apply, or empty when they may. */
    public Optional<String> refusal(Giveaway giveaway, Long memberId, boolean chargesPoints) {
        if (giveaway.getMinJoinDays() != null) {
            var joined = entityManager.createQuery("select u.createdAt from User u where u.id = :id", Instant.class)
                    .setParameter("id", memberId).getSingleResult();
            if (joined.plus(Duration.ofDays(giveaway.getMinJoinDays())).isAfter(Instant.now())) {
                return Optional.of("가입한 지 " + giveaway.getMinJoinDays() + "일이 지난 회원만 신청할 수 있습니다.");
            }
        }
        long held = points.balance(memberId).orElse(0L);
        if (giveaway.getMinPoints() != null && held < giveaway.getMinPoints()) {
            return Optional.of("포인트가 " + giveaway.getMinPoints() + "점 이상인 회원만 신청할 수 있습니다. (보유 " + held + "점)");
        }
        if (chargesPoints && giveaway.getCostPoints() > 0 && held < giveaway.getCostPoints()) {
            return Optional.of("포인트가 부족합니다. 당첨되면 " + giveaway.getCostPoints() + "점이 빠집니다. (보유 " + held + "점)");
        }
        if (giveaway.getMinArticles() != null && count("select count(a) from Article a where a.author.id = :id",
                memberId) < giveaway.getMinArticles()) {
            return Optional.of("게시글을 " + giveaway.getMinArticles() + "개 이상 쓴 회원만 신청할 수 있습니다.");
        }
        if (giveaway.getMinComments() != null && count(
                "select count(c) from ArticleComment c where c.author.id = :id and c.deleted = false and c.note = false", memberId)
                < giveaway.getMinComments()) {
            return Optional.of("댓글을 " + giveaway.getMinComments() + "개 이상 쓴 회원만 신청할 수 있습니다.");
        }
        return Optional.empty();
    }

    private long count(String jpql, Long memberId) {
        return entityManager.createQuery(jpql, Long.class).setParameter("id", memberId).getSingleResult();
    }
}
