package com.javaboard.service.board;

import com.javaboard.repository.board.ArticleSummaryRepository;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Tells the number of a post that is gone from one that was never given, without keeping a record of deleted posts:
 * numbers go up and are not used again, so a missing post numbered up to the last one was there once. Only the highest
 * number seen is kept in memory; a higher one asked for reads the last number again. After a restart the very last
 * posts, if deleted, count as never given until a newer post is written.
 * <p>A post on another board is missing here too and gets the same answer, so the answer never tells that it exists.
 */
@Component
public class DeletedPosts {

    private final ArticleSummaryRepository posts;
    private final AtomicLong last = new AtomicLong();

    public DeletedPosts(ArticleSummaryRepository posts) {
        this.posts = posts;
    }

    /** Whether the number of a post that was not found had been given to a post. */
    public boolean wasGiven(long missingId) {
        if (missingId < 1) {
            return false;
        }
        return missingId <= last.get() || missingId <= seen(posts.findLastId().orElse(0L));
    }

    /** The last post may be the one deleted: its number is remembered. */
    @EventListener
    public void onArticleDeleting(ArticleDeletingEvent event) {
        seen(event.articleId());
    }

    private long seen(long id) {
        return last.accumulateAndGet(id, Math::max);
    }
}
