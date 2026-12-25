package com.javaboard.service.board;

import com.javaboard.dto.board.BoardMenu;
import com.javaboard.dto.common.PageNavigation;
import com.javaboard.repository.board.ArticleSummaryRepository;
import com.javaboard.repository.board.BoardEntry;
import com.javaboard.service.board.ArticleQueryService.RecentArticle;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 최근 게시글 page by page: the posts of every board the viewer may list together, newest first, for who reads all that
 * is new without opening board after board. The home page's box shows the first of them ({@code BoardHomeService}).
 * Boards that list only one's own posts (1:1 문의) are left out, as there. It goes {@value #PAGES} pages back; older
 * posts are on their boards' lists. What visitors see is kept a few seconds ({@link VisitorCache}).
 */
@Service
public class RecentPosts {

    static final int ROWS = 20;
    static final int PAGES = 50;

    private final BoardAccess access;
    private final BoardDirectory directory;
    private final ArticleSummaryRepository summaries;
    private final ArticleQueryService articles;
    private final VisitorCache visitorCache;

    public RecentPosts(BoardAccess access, BoardDirectory directory, ArticleSummaryRepository summaries,
                       ArticleQueryService articles, VisitorCache visitorCache) {
        this.access = access;
        this.directory = directory;
        this.summaries = summaries;
        this.articles = articles;
        this.visitorCache = visitorCache;
    }

    /**
     * One page of them.
     *
     * @param recommending the ids of the viewer's boards whose lists show recommendations: only their posts show them
     *                     here, and with none of these boards the list has no such column
     */
    public record Listed(List<RecentArticle> posts, PageNavigation navigation, Set<Long> recommending) {

        private static final Listed NONE = new Listed(List.of(), PageNavigation.of(1, 1), Set.of());
    }

    /** Page {@code page} (1-based; past the end shows the last page) for this viewer ({@code null}: a visitor). */
    @Transactional(readOnly = true)
    public Listed page(Authentication authentication, Long viewerId, int page) {
        var boards = access.menu(authentication).stream().flatMap(group -> group.boards().stream())
                .filter(BoardMenu.Item::everyPost).map(BoardMenu.Item::id).toList();
        if (boards.isEmpty()) {
            return Listed.NONE;
        }
        int asked = Math.clamp(page, 1, PAGES);
        return viewerId == null ? visitorCache.get("recent", () -> read(boards, null, asked), boards, asked)
                : read(boards, viewerId, asked);
    }

    private Listed read(List<Long> boards, Long viewerId, int page) {
        // The first page is read first: when it is not full it holds every post, so they need no count.
        var first = page == 1 ? summaries.findNewest(boards, PageRequest.of(0, ROWS)) : null;
        int total = first != null && first.size() < ROWS ? first.size()
                : summaries.findSomeIds(boards, Limit.of(ROWS * PAGES)).size();
        int pages = Math.max(1, (total + ROWS - 1) / ROWS);
        int current = Math.min(page, pages);
        var found = first != null ? first : summaries.findNewest(boards, PageRequest.of(current - 1, ROWS));
        return new Listed(articles.withBoards(found, viewerId), PageNavigation.of(current, pages),
                boards.stream().map(directory::byId).flatMap(Optional::stream).filter(BoardEntry::listsRecommends)
                        .map(BoardEntry::id).collect(Collectors.toUnmodifiableSet()));
    }
}
