package com.javaboard.service.point;

import com.javaboard.domain.board.Board;
import com.javaboard.dto.point.WriteCost;
import com.javaboard.service.board.ArticleSavedEvent;

import java.util.Optional;

/**
 * Another way than points to pay for writing a post, a bean of a site or module. Asked only for posts that take points
 * (new posts, replies and posts put up again, on the web and in the app); the first that pays counts.
 */
public interface WritePayment {

    /**
     * Pays for the post just written, in its transaction; {@code false} leaves it to the member's points.
     *
     * @param price the points it would take, above 0
     */
    boolean pays(ArticleSavedEvent event, int price);

    /** What the form says beside its 글쓰기 button before the member writes; empty says nothing, as without this bean. */
    Optional<WriteCost> note(Board board, Long memberId, int price);

    /**
     * Whether it would pay for a post now, asked before the member writes when their points do not reach. A bean that does
     * not say may pay: the form opens, and a member who can pay with neither is refused when they send, as before.
     */
    default boolean covers(Board board, Long memberId, int price) {
        return true;
    }

    /** What is told beside the points to a member short of both; empty tells of the points only. */
    default Optional<Means> means(Board board, Long memberId, int price) {
        return Optional.empty();
    }

    /**
     * @param takes what a post takes, before the points: "쿠폰 1장이나"
     * @param has   what the member has: "쿠폰 0장"
     */
    record Means(String takes, String has) {
    }
}
