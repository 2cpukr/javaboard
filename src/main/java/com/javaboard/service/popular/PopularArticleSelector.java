package com.javaboard.service.popular;

import com.javaboard.repository.common.NewTransaction;
import com.javaboard.domain.popular.PopularArticle;
import com.javaboard.repository.popular.PopularArticleRepository;
import com.javaboard.repository.popular.PopularCandidate;
import com.javaboard.service.board.ArticleCopiedEvent;
import com.javaboard.service.board.ArticleCountedEvent;
import com.javaboard.service.board.ArticleDeletingEvent;
import com.javaboard.service.board.BoardUpdatedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;
import java.util.function.Supplier;

/**
 * Registers popular posts (인기글) as soon as they meet their board's criteria: a post when its views or votes change,
 * and a board's posts when its settings are saved. It runs after that change commits, in a transaction of its own, so
 * it never holds up or undoes the reading or voting; a post registered by another request at the same time is left
 * as it is. Blocked posts keep their row and so are never registered again. A post's row goes with the post and
 * moves with it.
 */
@Component
public class PopularArticleSelector {

    private static final Logger log = LoggerFactory.getLogger(PopularArticleSelector.class);
    private static final int IDS_AT_ONCE = 500;

    private final PopularArticleRepository popular;
    private final NewTransaction transaction;

    public PopularArticleSelector(PopularArticleRepository popular, NewTransaction transaction) {
        this.popular = popular;
        this.transaction = transaction;
    }

    @TransactionalEventListener(fallbackExecution = true)
    public void onCounted(ArticleCountedEvent event) {
        var ids = List.copyOf(event.articleIds());
        // One query and one transaction for a batch of counted posts (views are written many posts at a time).
        for (int from = 0; from < ids.size(); from += IDS_AT_ONCE) {
            var some = ids.subList(from, Math.min(ids.size(), from + IDS_AT_ONCE));
            register(() -> popular.candidatesAmong(some));
        }
    }

    @TransactionalEventListener(fallbackExecution = true)
    public void onBoardUpdated(BoardUpdatedEvent event) {
        register(() -> popular.candidates(event.boardId()));
    }

    @EventListener
    public void onArticleDeleting(ArticleDeletingEvent event) {
        popular.deleteByArticle(event.articleId());
    }

    @EventListener
    public void onArticleCopied(ArticleCopiedEvent event) {
        if (event.move()) {
            popular.findByArticleId(event.sourceId())
                    .ifPresent(entry -> popular.save(entry.movedTo(event.copyId(), event.target().getId())));
        }
    }

    private void register(Supplier<List<PopularCandidate>> candidates) {
        try {
            transaction.run(() -> candidates.get().forEach(candidate -> candidate.criteria()
                    .reason(candidate.recommends(), candidate.views())
                    .ifPresent(reason -> popular.saveAndFlush(
                            new PopularArticle(candidate.articleId(), candidate.boardId(), reason)))));
        } catch (DataIntegrityViolationException alreadyRegistered) {
            // Another request registered the post first; the rest of a board's posts follow on their next count.
            log.debug("A popular post was registered by another request: {}", alreadyRegistered.toString());
        }
    }
}
