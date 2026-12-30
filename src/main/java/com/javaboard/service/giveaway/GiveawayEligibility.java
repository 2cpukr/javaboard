package com.javaboard.service.giveaway;

import com.javaboard.domain.giveaway.Giveaway;
import com.javaboard.domain.giveaway.GiveawayMethod;
import com.javaboard.dto.giveaway.GiveawayView;
import com.javaboard.service.point.PointQueryService;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.ToLongFunction;

/**
 * The author's conditions for applying to a giveaway: days since joining, points held, posts and comments written (on
 * any board; deleted comments do not count). Only the conditions the author set are checked, one query each, and only
 * when a member applies or may apply. Also: a giveaway that charges winners needs the member to hold that many points now.
 */
@Component
public class GiveawayEligibility {

    private final EntityManager entityManager;
    private final PointQueryService points;

    public GiveawayEligibility(EntityManager entityManager, PointQueryService points) {
        this.entityManager = entityManager;
        this.points = points;
    }

    /** One condition the author set: what it counts, how much it asks for, and why a member short of it is refused. */
    private record Rule(String label, long need, String unit, String refusal, ToLongFunction<Long> counted) {
    }

    private List<Rule> rules(Giveaway giveaway) {
        var rules = new ArrayList<Rule>();
        if (giveaway.getMinJoinDays() != null) {
            rules.add(new Rule("가입", giveaway.getMinJoinDays(), "일",
                    "가입한 지 " + giveaway.getMinJoinDays() + "일이 지난 회원만 신청할 수 있습니다.", this::daysSinceJoining));
        }
        if (giveaway.getMinPoints() != null) {
            rules.add(new Rule("포인트", giveaway.getMinPoints(), "점",
                    "포인트가 " + giveaway.getMinPoints() + "점 이상인 회원만 신청할 수 있습니다.", this::held));
        }
        if (giveaway.getMinArticles() != null) {
            rules.add(new Rule("게시글", giveaway.getMinArticles(), "개",
                    "게시글을 " + giveaway.getMinArticles() + "개 이상 쓴 회원만 신청할 수 있습니다.",
                    memberId -> count("select count(a) from Article a where a.author.id = :id", memberId)));
        }
        if (giveaway.getMinComments() != null) {
            rules.add(new Rule("댓글", giveaway.getMinComments(), "개",
                    "댓글을 " + giveaway.getMinComments() + "개 이상 쓴 회원만 신청할 수 있습니다.",
                    memberId -> count("select count(c) from ArticleComment c where c.author.id = :id and c.deleted = false "
                            + "and c.note = false", memberId)));
        }
        return rules;
    }

    /**
     * The conditions as the post shows them, e.g. "가입", "30일 이상".
     *
     * @param memberId the member who may apply, to be told which they meet, or {@code null} to only list them
     */
    public List<GiveawayView.Condition> conditions(Giveaway giveaway, Long memberId) {
        return rules(giveaway).stream().map(rule -> {
            var need = rule.need() + rule.unit() + " 이상";
            if (memberId == null) {
                return new GiveawayView.Condition(rule.label(), need, null, null);
            }
            long mine = rule.counted().applyAsLong(memberId);
            return new GiveawayView.Condition(rule.label(), need, mine >= rule.need(), mine + rule.unit());
        }).toList();
    }

    /** Why the member may not apply, or empty when they may. */
    public Optional<String> refusal(Giveaway giveaway, Long memberId, boolean chargesPoints) {
        for (var rule : rules(giveaway)) {
            if (rule.counted().applyAsLong(memberId) < rule.need()) {
                return Optional.of(rule.refusal());
            }
        }
        if (chargesPoints && giveaway.getCostPoints() > 0) {
            long held = held(memberId);
            if (held < giveaway.getCostPoints()) {
                return Optional.of("포인트가 부족합니다. " + (giveaway.getMethod() == GiveawayMethod.FIRST_COME ? "신청할 때 " : "당첨되면 ")
                        + giveaway.getCostPoints() + "점이 빠집니다. (보유 " + held + "점)");
            }
        }
        return Optional.empty();
    }

    private long daysSinceJoining(Long memberId) {
        var joined = entityManager.createQuery("select u.createdAt from User u where u.id = :id", Instant.class)
                .setParameter("id", memberId).getSingleResult();
        return Duration.between(joined, Instant.now()).toDays();
    }

    private long held(Long memberId) {
        return points.balance(memberId).orElse(0L);
    }

    private long count(String jpql, Long memberId) {
        return entityManager.createQuery(jpql, Long.class).setParameter("id", memberId).getSingleResult();
    }
}
