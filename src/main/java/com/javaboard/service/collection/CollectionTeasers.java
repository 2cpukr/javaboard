package com.javaboard.service.collection;

import com.javaboard.domain.board.ArticleSummary;
import com.javaboard.domain.board.Board;
import com.javaboard.service.board.ArticleSavedEvent;
import com.javaboard.service.board.PostTeasers;
import com.javaboard.service.common.RecentCache;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The start and the picture of the posts in collections, kept in this server's memory: they change seldom, and making
 * them reads the posts' text and files. Only these are kept, never which posts a viewer sees: {@link CollectionReader}
 * asks the database and the boards' rules for that on every request, so a post deleted, made secret or closed off is
 * gone from the very next page. An edited post is read again at once (its change time is part of the key, and saving it
 * drops it, for an edit of its files alone); a change made on another server to the files alone shows within {@link #KEPT}.
 */
@Component
class CollectionTeasers {

    static final Duration KEPT = Duration.ofMinutes(10);
    private static final int MAX_POSTS = 5_000;

    /** The board's code is in the picture's address. */
    private record Key(String boardCode, Long articleId, Instant updatedAt) {

        static Key of(Board board, ArticleSummary post) {
            return new Key(board.getCode(), post.getId(), post.getUpdatedAt());
        }
    }

    private final PostTeasers teasers;
    private final RecentCache<Key, PostTeasers.Teaser> kept = new RecentCache<>(MAX_POSTS, KEPT);
    /** Counts saved posts, so what was read while one was being saved is not kept. */
    private long saves;

    CollectionTeasers(PostTeasers teasers) {
        this.teasers = teasers;
    }

    /** By post id; only for posts whose text the viewer may see. */
    Map<Long, PostTeasers.Teaser> of(Board board, Collection<ArticleSummary> posts) {
        var found = new HashMap<Long, PostTeasers.Teaser>();
        var missing = new ArrayList<ArticleSummary>();
        for (var post : posts) {
            kept.get(Key.of(board, post)).ifPresentOrElse(teaser -> found.put(post.getId(), teaser), () -> missing.add(post));
        }
        if (!missing.isEmpty()) {
            long before = saves();
            var read = teasers.of(board, missing.stream().map(ArticleSummary::getId).toList());
            keep(before, board, missing, read);
            found.putAll(read);
        }
        return found;
    }

    private synchronized long saves() {
        return saves;
    }

    private synchronized void keep(long before, Board board, List<ArticleSummary> posts, Map<Long, PostTeasers.Teaser> read) {
        if (saves == before) {
            posts.stream().filter(post -> read.containsKey(post.getId()))
                    .forEach(post -> kept.put(Key.of(board, post), read.get(post.getId())));
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public synchronized void onSaved(ArticleSavedEvent event) {
        if (!event.created()) {
            saves++;
            kept.removeIf(key -> key.articleId().equals(event.articleId()));
        }
    }
}
