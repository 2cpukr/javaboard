package com.javaboard.service.message;

import com.javaboard.domain.board.ArticleHead;
import com.javaboard.domain.message.MessageBlockId;
import com.javaboard.repository.message.MessageBlockRepository;
import com.javaboard.service.board.CoveredPosts;
import com.javaboard.service.common.RecentCache;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * The public ids of the members a member blocked, for hiding what they wrote from that member: pages and the app
 * name them "차단한 회원" in lists and cover their posts' and comments' text ({@link #NAME}, {@link #POST},
 * {@link #COMMENT}). The block list is read once and kept in memory per member (a few ids each) until it changes
 * ({@link MemberBlocksChangedEvent}) or for {@link #TTL}, so pages add no query; shared caches (the home page's recent
 * posts) stay as they are and are changed only when drawn. Visitors and members who blocked nobody see everything.
 * Blocking is the message block ({@link MessageBlockService}): one list for messages and content.
 */
@Service("blockedMembers")
public class BlockedMembers implements CoveredPosts {

    public static final String NAME = "차단한 회원";
    public static final String POST = "차단한 회원의 글입니다.";
    public static final String COMMENT = "차단한 회원의 댓글입니다.";

    static final Duration TTL = Duration.ofMinutes(10);
    private static final Set<String> NONE = Collections.unmodifiableSet(new HashSet<>());

    private final MessageBlockRepository blocks;
    private final RecentCache<Long, Set<String>> lists = new RecentCache<>(10_000, TTL);

    public BlockedMembers(MessageBlockRepository blocks) {
        this.blocks = blocks;
    }

    /** The public ids {@code userId} blocked; empty for {@code null} (a visitor). Supports {@code contains(null)}. */
    public Set<String> keysOf(Long userId) {
        if (userId == null) {
            return NONE;
        }
        var known = lists.get(userId);
        if (known.isPresent()) {
            return known.get();
        }
        var found = blocks.findBlockedPublicIds(userId);
        var keys = found.isEmpty() ? NONE : Collections.unmodifiableSet(new HashSet<>(found));
        lists.put(userId, keys);
        return keys;
    }

    /** A post of a member the reader blocked: no query for the many readers who blocked nobody. */
    @Override
    public boolean covers(Long readerId, ArticleHead post) {
        return post.getAuthorId() != null && !keysOf(readerId).isEmpty()
                && blocks.existsById(new MessageBlockId(readerId, post.getAuthorId()));
    }

    /** Whether the author with this public id is one the viewer blocked. */
    public static boolean hides(Set<String> blocked, String authorKey) {
        return authorKey != null && blocked.contains(authorKey);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    void forget(MemberBlocksChangedEvent event) {
        lists.removeIf(event.blockerId()::equals);
    }
}
