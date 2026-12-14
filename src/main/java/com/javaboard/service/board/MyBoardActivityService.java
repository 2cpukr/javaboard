package com.javaboard.service.board;

import com.javaboard.domain.board.ArticleHead;
import com.javaboard.domain.board.ArticleComment;
import com.javaboard.domain.board.ArticleScrap;
import com.javaboard.dto.board.BoardMenu;
import com.javaboard.dto.common.PageNavigation;
import com.javaboard.dto.member.MyBoardActivity;
import com.javaboard.repository.board.ArticleCommentRepository;
import com.javaboard.repository.board.ArticleSummaryRepository;
import com.javaboard.repository.board.ArticleScrapSearch;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Function;

/**
 * The member's own posts and comments (마이페이지 내 글·내 댓글) and the posts they scrapped (스크랩), newest first, on the open boards they may read now
 * (like site search: a board they can no longer read is left out, and the post page checks the permission again).
 * Deleted comments are left out; deleted posts are gone with their comments.
 */
@Service
public class MyBoardActivityService {

    public static final int PAGE_SIZE = 20;

    private final BoardAccess boards;
    private final ArticleSummaryRepository articles;
    private final ArticleCommentRepository comments;
    private final CommentQueryService commentCounts;
    private final DisplayTime displayTime;
    private final ArticleScrapSearch scraps;

    public MyBoardActivityService(BoardAccess boards, ArticleSummaryRepository articles, ArticleCommentRepository comments,
                                  CommentQueryService commentCounts, DisplayTime displayTime,
                                  ArticleScrapSearch scraps) {
        this.scraps = scraps;
        this.boards = boards;
        this.articles = articles;
        this.comments = comments;
        this.commentCounts = commentCounts;
        this.displayTime = displayTime;
    }

    @Transactional(readOnly = true)
    public MyBoardActivity articles(Authentication authentication, Long userId, Long board, int page) {
        return list(authentication, new MyBoardActivity.Filter(board), page, ids -> articles.countByAuthor(userId, ids),
                (ids, pageable) -> articles.findByAuthor(userId, ids, pageable), this::articleRows);
    }

    @Transactional(readOnly = true)
    public MyBoardActivity comments(Authentication authentication, Long userId, Long board, int page) {
        return list(authentication, new MyBoardActivity.Filter(board), page, ids -> comments.countByAuthor(userId, ids),
                (ids, pageable) -> comments.findByAuthor(userId, ids, pageable), this::commentRows);
    }

    /**
     * The member's scraps, newest scrap first; their time is when they were scrapped. With {@code q} only those whose
     * post title has every word, and the board tabs count those.
     */
    @Transactional(readOnly = true)
    public MyBoardActivity scraps(Authentication authentication, Long userId, Long board, String q, int page) {
        var filter = new MyBoardActivity.Filter(board, q);
        var words = filter.words();
        return list(authentication, filter, page, ids -> scraps.countByBoard(userId, ids, words),
                (ids, pageable) -> scraps.find(userId, ids, words, pageable), this::scrapRows);
    }

    private <T> MyBoardActivity list(Authentication authentication, MyBoardActivity.Filter filter, int page,
                                     Function<Collection<Long>, List<Object[]>> count,
                                     BiFunction<Collection<Long>, Pageable, List<T>> find,
                                     BiFunction<List<T>, Map<Long, BoardMenu.Item>, List<MyBoardActivity.Row>> rows) {
        var readable = new LinkedHashMap<Long, BoardMenu.Item>();
        boards.readable(authentication).forEach(group -> group.boards().forEach(item -> readable.put(item.id(), item)));
        if (readable.isEmpty()) {
            return new MyBoardActivity(filter.onBoard(null), 0, List.of(), List.of(), PageNavigation.of(1, 0));
        }
        var counts = new HashMap<Long, Long>();
        for (var row : count.apply(readable.keySet())) {
            counts.put((Long) row[0], ((Number) row[1]).longValue());
        }
        var tabs = readable.values().stream().filter(item -> counts.containsKey(item.id()))
                .map(item -> new MyBoardActivity.Tab(item.id(), item.name(), counts.get(item.id()))).toList();
        long total = counts.values().stream().mapToLong(Long::longValue).sum();
        var board = filter.board();
        var shown = board != null && counts.containsKey(board) ? board : null;
        long matching = shown == null ? total : counts.get(shown);
        int pages = (int) ((matching + PAGE_SIZE - 1) / PAGE_SIZE);
        int current = Math.clamp(page, 1, Math.max(pages, 1));
        var found = matching == 0 ? List.<T>of()
                : find.apply(shown == null ? readable.keySet() : Set.of(shown), PageRequest.of(current - 1, PAGE_SIZE));
        return new MyBoardActivity(filter.onBoard(shown), total, tabs, rows.apply(found, readable),
                PageNavigation.of(current, pages));
    }

    private List<MyBoardActivity.Row> articleRows(List<? extends ArticleHead> found, Map<Long, BoardMenu.Item> readable) {
        var counts = commentCounts.counts(found);
        return found.stream().map(article -> {
            var item = readable.get(article.getBoard().getId());
            return new MyBoardActivity.Row(item.code(), item.name(), article.getId(), null, article.getTitle(), null,
                    displayTime.formatShort(article.getCreatedAt()), counts.getOrDefault(article.getId(), 0),
                    article.getViewCount(), null);
        }).toList();
    }

    private List<MyBoardActivity.Row> scrapRows(List<Object[]> found, Map<Long, BoardMenu.Item> readable) {
        var articleRows = articleRows(found.stream().map(row -> (ArticleHead) row[1]).toList(), readable);
        var rows = new ArrayList<MyBoardActivity.Row>();
        for (int i = 0; i < found.size(); i++) {
            var scrap = (ArticleScrap) found.get(i)[0];
            var row = articleRows.get(i);
            rows.add(new MyBoardActivity.Row(row.boardCode(), row.boardName(), row.articleId(), null, row.title(), null,
                    displayTime.formatShort(scrap.getCreatedAt()), row.comments(), row.views(), scrap.getId()));
        }
        return rows;
    }

    private List<MyBoardActivity.Row> commentRows(List<Object[]> found, Map<Long, BoardMenu.Item> readable) {
        return found.stream().map(row -> {
            var comment = (ArticleComment) row[0];
            var article = (ArticleHead) row[1];
            var item = readable.get(article.getBoard().getId());
            return new MyBoardActivity.Row(item.code(), item.name(), article.getId(), comment.getId(), article.getTitle(),
                    comment.getContent(), displayTime.formatShort(comment.getCreatedAt()), 0, 0, null);
        }).toList();
    }
}
