package com.javaboard.service.point;

import com.javaboard.domain.board.VoteType;
import com.javaboard.domain.point.PointReason;
import com.javaboard.service.board.ArticleVotedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * A board's 추천 받기 points ({@code board_point_settings.recommended_points}), in the vote's transaction: the post's
 * author gets them when another member recommends it, once for each member and post ({@code point_once}, so pressing
 * again after taking it back gives nothing more), and loses them when that member takes the recommendation back or
 * turns it into a not-recommend. The target is {@code <post id>:<voter id>}. Off with the point system or the board's
 * points; a post without an account gets nothing.
 */
@Component
public class RecommendPointListener {

    private final PointLedger ledger;
    private final PointSettings settings;
    private final BoardPointSettingsService boards;

    public RecommendPointListener(PointLedger ledger, PointSettings settings, BoardPointSettingsService boards) {
        this.ledger = ledger;
        this.settings = settings;
        this.boards = boards;
    }

    @EventListener
    public void onVoted(ArticleVotedEvent event) {
        if (event.authorId() == null || !settings.enabled()) {
            return;
        }
        var refId = event.articleId() + ":" + event.voterId();
        if (event.after() == VoteType.UP) {
            var rules = boards.rules(event.boardId());
            if (rules.enabled() && rules.recommended() > 0) {
                ledger.apply(PointChange.once(event.authorId(), rules.recommended(), PointReason.RECOMMENDED, refId,
                        event.boardId()));
            }
        } else if (event.before() == VoteType.UP) {
            ledger.takeBack(event.authorId(), PointReason.RECOMMENDED, refId, event.boardId());
        }
    }
}
