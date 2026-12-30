package com.javaboard.service.market;

import com.javaboard.domain.board.MarketDeletedSales;
import com.javaboard.repository.board.ArticleSummaryRepository;
import com.javaboard.repository.board.MarketDeletedSalesRepository;
import com.javaboard.service.board.ArticleDeletingEvent;
import com.javaboard.service.member.MemberLookup;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Keeps a seller's counts ({@link MarketSales}) when they delete a post (user decision 2026-12-30): the post is added to
 * the member's numbers in the transaction that deletes it, so it is counted once, as a post or as a deleted one. A post
 * a board manager deletes or moves away is not a sale of this board and leaves no number.
 */
@Component
public class MarketDeletions {

    private final ArticleSummaryRepository summaries;
    private final MarketDeletedSalesRepository deleted;
    private final MemberLookup members;

    public MarketDeletions(ArticleSummaryRepository summaries, MarketDeletedSalesRepository deleted, MemberLookup members) {
        this.summaries = summaries;
        this.deleted = deleted;
        this.members = members;
    }

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void onArticleDeleting(ArticleDeletingEvent event) {
        if (event.byAuthor()) {
            summaries.findTrade(event.boardId(), event.articleId(), MarketBoardSkin.ID)
                    .ifPresent(status -> add(event.memberId(), event.boardId(), MarketStatus.of(status)));
        }
    }

    private void add(Long userId, Long boardId, MarketStatus status) {
        long sold = status == MarketStatus.SOLD ? 1 : 0;
        long unsold = status == MarketStatus.UNSOLD ? 1 : 0;
        if (deleted.add(userId, boardId, sold, unsold) > 0) {
            return;
        }
        // The first one: one request at a time, so two posts deleted at once make one row.
        members.hold(userId);
        if (deleted.add(userId, boardId, sold, unsold) == 0) {
            deleted.save(new MarketDeletedSales(userId, boardId, 1, sold, unsold));
        }
    }
}
