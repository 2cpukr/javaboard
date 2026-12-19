package com.javaboard.service.board;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.dto.board.ArticleRow;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.board.ArticleQueryService.RecentArticle;
import com.javaboard.service.common.RecentCache;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The home page's newest posts kept in this server's memory for site setting {@value #KEY} minutes (0: not kept), the
 * same for every visitor (rows are made without a viewer, as before: a secret post shows as the list shows it). A
 * board's entries go as soon as one of its posts or comments is written, changed or deleted, so most home pages read
 * no posts at all. With several servers each keeps its own (a change on one server reaches the others within the
 * time).
 */
@Component
public class HomeCache implements SiteSettingDefinitions {

    public static final String KEY = "home.cache_minutes";
    static final int DEFAULT = 10;
    static final int MAX = 1440;
    private static final int MAX_ENTRIES = 2_000;

    /** A board widget's posts for visitors who can ({@code canRead}) or cannot read the board. */
    record WidgetKey(Long boardId, boolean canRead, int posts) {
    }

    /** The widget's rows and what its skin adds to them. */
    record WidgetContent(List<ArticleRow> rows, Map<String, Object> extras) {
    }

    private final CachedSetting<Integer> minutes;
    private final RecentCache<WidgetKey, WidgetContent> widgets = new RecentCache<>(MAX_ENTRIES, RecentCache.FOREVER);
    private final RecentCache<List<Long>, List<RecentArticle>> recent = new RecentCache<>(MAX_ENTRIES, RecentCache.FOREVER);
    /** Counts the boards forgotten so far ({@link #generation()}). */
    private long generation;

    public HomeCache(SiteSettingRepository settings,
                     @Value("${javaboard.board.settings-cache-ttl:60s}") Duration settingsCacheTtl) {
        this.minutes = new CachedSetting<>(settings, KEY,
                value -> Optional.of(SiteSettingDefinition.clampedNumber(value, 0, MAX, DEFAULT)), DEFAULT,
                settingsCacheTtl);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.LAYOUT;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(SiteSettingDefinition.number(KEY, DEFAULT, 0, MAX,
                "홈 화면 최근 글·게시판 최신글을 서버 메모리에 몇 분 둘지 (0이면 매번 읽음, 0~1440; 글·댓글이 바뀐 게시판은 바로 새로 읽음)",
                "홈 화면 캐시 시간은 0~1440 사이의 정수(분)로 입력하세요."));
    }

    /**
     * Taken before reading posts and handed back to the puts: when a post or comment changed (and its board was
     * forgotten) after it was taken, what was read may be from before the change and is not kept, so a deleted or
     * newly secret post does not come back for the whole time (design review 02, R06).
     */
    synchronized long generation() {
        return generation;
    }

    Optional<WidgetContent> widget(WidgetKey key) {
        return widgets.get(key);
    }

    synchronized void putWidget(WidgetKey key, WidgetContent content, long readAt) {
        if (readAt == generation) {
            widgets.put(key, content, ttl());
        }
    }

    /** The newest posts over these boards (ids sorted). */
    Optional<List<RecentArticle>> recent(List<Long> boardIds) {
        return recent.get(boardIds);
    }

    synchronized void putRecent(List<Long> boardIds, List<RecentArticle> rows, long readAt) {
        if (readAt == generation) {
            recent.put(boardIds, rows, ttl());
        }
    }

    private Duration ttl() {
        return Duration.ofMinutes(minutes.get());
    }

    /** Forgets what was kept of the board (its widget and the newest-post lists it is part of). */
    public synchronized void evict(Long boardId) {
        generation++;
        widgets.removeIf(key -> key.boardId().equals(boardId));
        recent.removeIf(key -> key.contains(boardId));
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
    public void onCommentWritten(CommentWrittenEvent event) {
        evict(event.boardId());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onCommentDeleting(CommentDeletingEvent event) {
        evict(event.boardId());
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
            widgets.removeIf(key -> true);
            recent.removeIf(key -> true);
        }
    }
}
