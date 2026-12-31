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
}
