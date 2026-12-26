package com.javaboard.service.board;

import com.javaboard.domain.board.ArticleHead;
import com.javaboard.domain.board.ArticleComment;
import com.javaboard.domain.board.ArticleScrap;
import com.javaboard.dto.board.BoardMenu;
import com.javaboard.dto.common.PageNavigation;
import com.javaboard.dto.common.SearchWords;
import com.javaboard.dto.member.MyBoardActivity;
import com.javaboard.repository.board.ArticleCommentRepository;
import com.javaboard.repository.board.ArticleSummaryRepository;
import com.javaboard.repository.board.ArticleScrapSearch;
import com.javaboard.service.settings.DisplayTime;
import com.javaboard.service.common.IdCounts;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * The member's own posts and comments (마이페이지 내 글·내 댓글) and the posts they scrapped (스크랩), newest first, on the open boards they may read now
 * (like site search: a board they can no longer read is left out, and the post page checks the permission again).
 * Deleted comments are left out; deleted posts are gone with their comments. An administrator looking at someone else's
 * ({@link #articlesOf}, {@link #commentsOf}) sees no more than on the boards themselves: nothing of a 1:1 문의 board they
 * do not manage, and no text of a secret comment there.
 */
@Service
public class MyBoardActivityService {

    public static final int PAGE_SIZE = 20;

    private final BoardAccess boards;
    private final ArticleSummaryRepository articles;
    private final ArticleCommentRepository comments;
    private final DisplayTime displayTime;
    private final ArticleScrapSearch scraps;
    private final MyPostStates states;

    public MyBoardActivityService(BoardAccess boards, ArticleSummaryRepository articles, ArticleCommentRepository comments,
                                  DisplayTime displayTime,
                                  ArticleScrapSearch scraps, MyPostStates states) {
        this.states = states;
        this.scraps = scraps;
        this.boards = boards;
        this.articles = articles;
        this.comments = comments;
        this.displayTime = displayTime;
    }

    /** The member's posts, on a board whose posts have states (중고장터) those in one state ({@code null} or another: all). */
    @Transactional(readOnly = true)
    public MyBoardActivity articles(Authentication authentication, Long userId, Long board, String state, int page) {
        return articles(own(authentication), userId, board, state, page, true);
    }

    /** Another member's posts, as this viewer may see them. */
    @Transactional(readOnly = true)
    public MyBoardActivity articlesOf(Authentication viewer, Long userId, Long board, int page) {
        return articles(others(viewer), userId, board, null, page, false);
    }

    private MyBoardActivity articles(Shown shown, Long userId, Long board, String state, int page, boolean own) {
        var tabs = own && shown.boards().containsKey(board) ? states.tabs(userId, board) : List.<MyBoardActivity.StateTab>of();
        var chosen = tabs.stream().filter(tab -> tab.key().equals(state)).findFirst().orElse(null);
        var filter = new MyBoardActivity.Filter(board).inState(chosen == null ? null : chosen.key());
        return list(shown, filter, tabs, page, ids -> articles.countByAuthor(userId, ids), (ids, pageable) -> chosen == null
                        ? articles.findByAuthor(userId, ids, pageable) : states.find(chosen.key(), userId, board, pageable),
                (found, readable) -> states.marked(articleRows(found, readable), found, own));
    }

    @Transactional(readOnly = true)
    public MyBoardActivity comments(Authentication authentication, Long userId, Long board, int page) {
        return comments(own(authentication), userId, board, page);
    }

    /** Another member's comments, as this viewer may see them. */
    @Transactional(readOnly = true)
    public MyBoardActivity commentsOf(Authentication viewer, Long userId, Long board, int page) {
        return comments(others(viewer), userId, board, page);
    }

    private MyBoardActivity comments(Shown shown, Long userId, Long board, int page) {
        return list(shown, new MyBoardActivity.Filter(board), List.of(), page, ids -> comments.countByAuthor(userId, ids),
                (ids, pageable) -> comments.findByAuthor(userId, ids, pageable),
                (found, readable) -> commentRows(found, readable, shown.secretsOn()));
    }

    /**
     * The member's scraps, newest scrap first; their time is when they were scrapped. With {@code q} only those whose
     * post title has every word, and the board tabs count those.
     */
    @Transactional(readOnly = true)
    public MyBoardActivity scraps(Authentication authentication, Long userId, Long board, String q, int page) {
        var filter = new MyBoardActivity.Filter(board, q);
        var words = filter.words();
        return list(own(authentication), filter, List.of(), page, ids -> scraps.countByBoard(userId, ids, words),
                (ids, pageable) -> scraps.find(userId, ids, words, pageable), this::scrapRows);
    }

    /** The first {@code rows} of each of the member's lists; nothing is counted, and the boards are looked at once. */
    @Transactional(readOnly = true)
    public MyBoardActivity.Newest newest(Authentication authentication, Long userId, int rows) {
        var own = own(authentication);
        var readable = own.boards();
        if (readable.isEmpty()) {
            return new MyBoardActivity.Newest(List.of(), List.of(), List.of());
        }
        var ids = readable.keySet();
        var first = PageRequest.of(0, rows);
        return new MyBoardActivity.Newest(articleRows(articles.findByAuthor(userId, ids, first), readable),
                commentRows(comments.findByAuthor(userId, ids, first), readable, own.secretsOn()),
                scrapRows(scraps.find(userId, ids, SearchWords.of(null), first), readable));
    }

    /** The boards a list covers, and on which of them the viewer reads secret comments. */
    private record Shown(Map<Long, BoardMenu.Item> boards, Predicate<Long> secretsOn) {
    }

    private Shown own(Authentication authentication) {
        return new Shown(items(boards.readable(authentication)), boardId -> true);
    }

    private Shown others(Authentication viewer) {
        var managed = items(boards.managed(viewer)).keySet();
        var shown = items(boards.readable(viewer));
        shown.values().removeIf(item -> !item.everyPost() && !managed.contains(item.id()));
        return new Shown(shown, managed::contains);
    }

    private static Map<Long, BoardMenu.Item> items(List<BoardMenu> menu) {
        var items = new LinkedHashMap<Long, BoardMenu.Item>();
        menu.forEach(group -> group.boards().forEach(item -> items.put(item.id(), item)));
        return items;
    }

    private <T> MyBoardActivity list(Shown on, MyBoardActivity.Filter filter, List<MyBoardActivity.StateTab> states, int page,
                                     Function<Collection<Long>, List<Object[]>> count,
                                     BiFunction<Collection<Long>, Pageable, List<T>> find,
                                     BiFunction<List<T>, Map<Long, BoardMenu.Item>, List<MyBoardActivity.Row>> rows) {
        var readable = on.boards();
        if (readable.isEmpty()) {
            return new MyBoardActivity(filter.onBoard(null), 0, List.of(), List.of(), List.of(), PageNavigation.of(1, 0));
        }
        var counts = IdCounts.of(count.apply(readable.keySet()));
        var tabs = readable.values().stream().filter(item -> counts.containsKey(item.id()))
                .map(item -> new MyBoardActivity.Tab(item.id(), item.name(), counts.get(item.id()))).toList();
        long total = counts.values().stream().mapToLong(Long::longValue).sum();
        var board = filter.board();
        var shown = board != null && counts.containsKey(board) ? board : null;
        var kept = shown == null ? filter.onBoard(null) : filter;
        long matching = shown == null ? total : states.stream().filter(tab -> tab.key().equals(filter.state()))
                .mapToLong(MyBoardActivity.StateTab::count).findFirst().orElse(counts.get(shown));
        int pages = (int) ((matching + PAGE_SIZE - 1) / PAGE_SIZE);
        int current = Math.clamp(page, 1, Math.max(pages, 1));
        var found = matching == 0 ? List.<T>of()
                : find.apply(shown == null ? readable.keySet() : Set.of(shown), PageRequest.of(current - 1, PAGE_SIZE));
        return new MyBoardActivity(kept, total, tabs, shown == null ? List.of() : states, rows.apply(found, readable),
                PageNavigation.of(current, pages));
    }

    private List<MyBoardActivity.Row> articleRows(List<? extends ArticleHead> found, Map<Long, BoardMenu.Item> readable) {
        return found.stream().map(article -> {
            var item = readable.get(article.getBoard().getId());
            return new MyBoardActivity.Row(item.code(), item.name(), article.getId(), null, article.getTitle(), null,
                    displayTime.formatShort(article.getCreatedAt()), article.getCommentCount(),
                    article.getViewCount(), null, article.isSecret());
        }).toList();
    }

    private List<MyBoardActivity.Row> scrapRows(List<Object[]> found, Map<Long, BoardMenu.Item> readable) {
        var articleRows = articleRows(found.stream().map(row -> (ArticleHead) row[1]).toList(), readable);
        var rows = new ArrayList<MyBoardActivity.Row>();
        for (int i = 0; i < found.size(); i++) {
            var scrap = (ArticleScrap) found.get(i)[0];
            var row = articleRows.get(i);
            rows.add(new MyBoardActivity.Row(row.boardCode(), row.boardName(), row.articleId(), null, row.title(), null,
                    displayTime.formatShort(scrap.getCreatedAt()), row.comments(), row.views(), scrap.getId(),
                    row.secret()));
        }
        return rows;
    }

    private List<MyBoardActivity.Row> commentRows(List<Object[]> found, Map<Long, BoardMenu.Item> readable,
                                                    Predicate<Long> secretsOn) {
        return found.stream().map(row -> {
            var comment = (ArticleComment) row[0];
            var article = (ArticleHead) row[1];
            var item = readable.get(article.getBoard().getId());
            return new MyBoardActivity.Row(item.code(), item.name(), article.getId(), comment.getId(), article.getTitle(),
                    comment.isSecret() && !secretsOn.test(item.id()) ? SecretAccess.HIDDEN_COMMENT : comment.getContent(),
                    displayTime.formatShort(comment.getCreatedAt()), 0, 0, null, false);
        }).toList();
    }
}
