package com.javaboard.service.board.home;

import com.javaboard.service.board.ArticleCopiedEvent;
import com.javaboard.service.board.ArticleDeletingEvent;
import com.javaboard.service.board.ArticleFlagsChangedEvent;
import com.javaboard.service.board.ArticleSavedEvent;
import com.javaboard.service.board.BoardDeletingEvent;
import com.javaboard.service.board.BoardUpdatedEvent;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.NumberSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.board.ArticleQueryService.RecentPost;
import com.javaboard.service.common.RecentCache;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Function;

/**
 * The home page's posts kept in this server's memory for site setting {@value #KEY} minutes (0: not kept): per board,
 * its newest posts ({@link BoardPosts}, enough for the newest-post list and its widget), the same for every visitor
 * (rows are made without a viewer: a secret post shows as the list shows it), and what a widget's skin adds to them
 * for visitors who can or cannot read the board. A board's entries go as soon as one of its posts is written, changed
 * or deleted, so only that board is read again; comments do not clear them, so comment counts (and views) may show
 * that many minutes late (design review 03, B1). With several servers each keeps its own (a change on one server
 * reaches the others within the time). Home pages that miss the same board at the same time read it once: the others
 * wait for that read (at most {@link #WAIT}) instead of reading too (design review 03, R03).
 */
@Component
public class HomeCache implements SiteSettingDefinitions {

    public static final String KEY = "home.cache_minutes";
    private static final int MAX_ENTRIES = 2_000;
    /** How long a home page waits for another's read of a board before reading it itself. */
    static final Duration WAIT = Duration.ofSeconds(5);
    private static final NumberSetting SETTING = new NumberSetting(KEY, 10, 0, 1440);

    /**
     * A board's newest posts for the home page, newest first, with what the page needs of the board: whether it lists
     * everyone's posts (only then it has a widget) and its latest-post skin. {@code asked} is how many the home page
     * needed when they were read: once the administrator places more, fewer kept ones are read again. {@code general}
     * are its newest posts without its sellers', for members who left "일반판매" on (the same on a board without sellers).
     */
    record BoardPosts(boolean everyone, String latestSkin, int asked, List<RecentPost> posts, List<RecentPost> general) {

        /** As a member who left "일반판매" on sees the board. */
        BoardPosts narrowed() {
            return new BoardPosts(everyone, latestSkin, asked, general, general);
        }
    }

    /** What a board widget's skin adds to its {@code rows} posts for visitors who can ({@code canRead}) or cannot read the board, {@code narrowed} to "일반판매" or not. */
    record ExtrasKey(Long boardId, boolean canRead, int rows, boolean narrowed) {
    }

    private final CachedSetting<Integer> minutes;
    private final RecentCache<Long, BoardPosts> posts = new RecentCache<>(MAX_ENTRIES, RecentCache.FOREVER);
    private final RecentCache<ExtrasKey, Map<String, Object>> extras = new RecentCache<>(MAX_ENTRIES, RecentCache.FOREVER);
    /** The boards being read now, each by one home page: the others wait for it. */
    private final ConcurrentHashMap<Long, CompletableFuture<BoardPosts>> reading = new ConcurrentHashMap<>();
    /** Counts the boards forgotten so far ({@link #generation()}). */
    private long generation;

    public HomeCache(SettingCache settings) {
        this.minutes = settings.number(SETTING);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.LAYOUT;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(SETTING.definition(
                "홈 화면 최근 글·게시판 최신글을 서버 메모리에 몇 분 둘지 (0이면 매번 읽음, 0~1440; 글이 바뀐 게시판은 바로 새로 읽고, 댓글 수·조회수는 이 시간만큼 늦게 바뀜)",
                "홈 화면 캐시 시간은 0~1440 사이의 정수(분)로 입력하세요."));
    }

    /**
     * Taken before reading posts and handed back to the puts: when a post changed (and its board was
     * forgotten) after it was taken, what was read may be from before the change and is not kept, so a deleted or
     * newly secret post does not come back for the whole time (design review 02, R06).
     */
    synchronized long generation() {
        return generation;
    }

    Optional<BoardPosts> posts(Long boardId) {
        return posts.get(boardId);
    }

    /**
     * These boards' newest posts, read with {@code asked} posts or more: the kept ones; those another home page is reading now, waited for; the rest read
     * together by {@code read} (boards it leaves out have none) and kept if no board changed since {@code readAt}.
     * When the other read fails or takes longer than {@link #WAIT}, the board is read here too. Only this page's
     * boards wait, and a page reads its own boards before it waits, so pages never wait for each other in a ring.
     */
    Map<Long, BoardPosts> posts(Collection<Long> boardIds, int asked, long readAt,
                                Function<List<Long>, Map<Long, BoardPosts>> read) {
        var found = new HashMap<Long, BoardPosts>();
        var mine = new LinkedHashMap<Long, CompletableFuture<BoardPosts>>();
        var others = new LinkedHashMap<Long, CompletableFuture<BoardPosts>>();
        for (var id : boardIds) {
            var kept = kept(id, asked);
            if (kept.isPresent()) {
                found.put(id, kept.get());
                continue;
            }
            var future = new CompletableFuture<BoardPosts>();
            var other = reading.putIfAbsent(id, future);
            if (other == null) {
                mine.put(id, future);
            } else {
                others.put(id, other);
            }
        }
        if (!mine.isEmpty()) {
            try {
                // Another page may have kept some between the look above and taking their reads.
                var missing = new ArrayList<Long>();
                mine.forEach((id, future) -> kept(id, asked).ifPresentOrElse(kept -> {
                    found.put(id, kept);
                    future.complete(kept);
                }, () -> missing.add(id)));
                if (!missing.isEmpty()) {
                    var loaded = read.apply(missing);
                    for (var id : missing) {
                        var value = loaded.get(id);
                        if (value != null) {
                            putPosts(id, value, readAt);
                            found.put(id, value);
                        }
                        mine.get(id).complete(value);
                    }
                }
            } catch (RuntimeException | Error e) {
                mine.values().forEach(future -> future.completeExceptionally(e));
                throw e;
            } finally {
                mine.forEach(reading::remove);
            }
        }
        var late = new ArrayList<Long>();
        others.forEach((id, future) -> {
            try {
                var value = future.get(WAIT.toMillis(), TimeUnit.MILLISECONDS);
                if (value != null) {
                    found.put(id, value);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                late.add(id);
            } catch (ExecutionException | TimeoutException e) {
                late.add(id);
            }
        });
        if (!late.isEmpty()) {
            read.apply(late).forEach((id, value) -> {
                putPosts(id, value, readAt);
                found.put(id, value);
            });
        }
        return found;
    }

    private Optional<BoardPosts> kept(Long boardId, int asked) {
        return posts.get(boardId).filter(kept -> kept.asked() >= asked);
    }

    synchronized void putPosts(Long boardId, BoardPosts value, long readAt) {
        if (readAt == generation) {
            posts.put(boardId, value, ttl());
        }
    }

    Optional<Map<String, Object>> extras(ExtrasKey key) {
        return extras.get(key);
    }

    synchronized void putExtras(ExtrasKey key, Map<String, Object> value, long readAt) {
        if (readAt == generation) {
            extras.put(key, value, ttl());
        }
    }

    private Duration ttl() {
        return Duration.ofMinutes(minutes.get());
    }

    /** Forgets what was kept of the board (its posts and what its widget adds). */
    public synchronized void evict(Long boardId) {
        generation++;
        posts.removeIf(boardId::equals);
        extras.removeIf(key -> key.boardId().equals(boardId));
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onArticleSaved(ArticleSavedEvent event) {
        evict(event.board().getId());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onArticleDeleting(ArticleDeletingEvent event) {
        evict(event.boardId());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onArticleCopied(ArticleCopiedEvent event) {
        evict(event.target().getId());
        evict(event.sourceBoardId());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onArticleFlagsChanged(ArticleFlagsChangedEvent event) {
        evict(event.boardId());
    }

    /** A board's name, skins or settings changed, or it is gone. */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onBoardUpdated(BoardUpdatedEvent event) {
        evict(event.boardId());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onBoardDeleting(BoardDeletingEvent event) {
        evict(event.boardId());
    }

    @TransactionalEventListener(fallbackExecution = true)
    public void onSaved(SiteSettingChangedEvent event) {
        if (KEY.equals(event.key())) {
            minutes.evict();
            posts.removeIf(key -> true);
            extras.removeIf(key -> true);
        }
    }
}
