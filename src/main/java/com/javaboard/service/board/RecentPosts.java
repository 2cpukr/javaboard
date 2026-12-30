package com.javaboard.service.board;

import com.javaboard.domain.board.ArticleSummary;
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

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 최근 게시글 page by page: the posts of every board the viewer may list together, newest first, for who reads all that
 * is new without opening board after board. The home page's box shows the first of them ({@code BoardHomeService}).
 * Boards that list only one's own posts (1:1 문의) are left out, as there. It goes {@value #PAGES} pages back; older
 * posts are on their boards' lists. What visitors see is kept a few seconds ({@link VisitorCache}), and so is what
 * members who may list the same boards see ({@link RecentPages}).
 */
@Service
public class RecentPosts {

    static final int ROWS = 20;
    static final int PAGES = 50;
    private static final int MOST = ROWS * PAGES;

    private final BoardAccess access;
    private final BoardDirectory directory;
    private final ArticleSummaryRepository summaries;
    private final ArticleQueryService articles;
    private final VisitorCache visitorCache;
    private final RecentPages pages;
    private final BoardPostCounts counts;

    public RecentPosts(BoardAccess access, BoardDirectory directory, ArticleSummaryRepository summaries,
                       ArticleQueryService articles, VisitorCache visitorCache, RecentPages pages,
                       BoardPostCounts counts) {
        this.pages = pages;
        this.counts = counts;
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

    /** A page made without a viewer, with its posts' authors in the same order ({@code null}: no member). */
    private record Kept(Listed listed, List<Long> authorIds) {

        private Listed forViewer(Long viewerId) {
            if (viewerId == null || !authorIds.contains(viewerId)) {
                return listed;
            }
            var posts = new ArrayList<RecentArticle>();
            for (int i = 0; i < authorIds.size(); i++) {
                var post = listed.posts().get(i);
                posts.add(viewerId.equals(authorIds.get(i)) ? post.own() : post);
            }
            return new Listed(List.copyOf(posts), listed.navigation(), listed.recommending());
        }
    }

    /** Page {@code page} (1-based; past the end shows the last page) for this viewer ({@code null}: a visitor). */
    @Transactional(readOnly = true)
    public Listed page(Authentication authentication, Long viewerId, int page) {
        var boards = boards(authentication);
        if (boards.isEmpty()) {
            return Listed.NONE;
        }
        int asked = Math.clamp(page, 1, PAGES);
        var kept = viewerId == null ? visitorCache.get("recent", () -> read(boards, asked), boards, asked)
                : pages.get(boards, asked, () -> read(boards, asked));
        return kept.forViewer(viewerId);
    }

    /** The page links from the first page, under the first posts of them on a phone's home page. */
    @Transactional(readOnly = true)
    public PageNavigation navigation(Authentication authentication) {
        var boards = boards(authentication);
        return boards.isEmpty() ? Listed.NONE.navigation() : PageNavigation.of(1, lastPage(boards));
    }

    private List<Long> boards(Authentication authentication) {
        return access.menu(authentication).stream().flatMap(group -> group.boards().stream())
                .filter(BoardMenu.Item::everyPost).map(BoardMenu.Item::id).toList();
    }

    private Kept read(List<Long> boards, int page) {
        // The first page is read first: when it is not full it holds every post, so they need no count.
        var first = page == 1 ? summaries.findNewest(boards, PageRequest.of(0, ROWS)) : null;
        int last = first != null && first.size() < ROWS ? 1 : lastPage(boards);
        int current = Math.min(page, last);
        var found = first != null ? first : summaries.findNewest(boards, PageRequest.of(current - 1, ROWS));
        if (found.isEmpty() && current > 1) {
            // The kept counts were too high: past the end the last page is shown, so they are counted again.
            boards.forEach(counts::forget);
            last = lastPage(boards);
            current = Math.min(page, last);
            found = summaries.findNewest(boards, PageRequest.of(current - 1, ROWS));
        }
        var listed = new Listed(articles.withBoards(found), PageNavigation.of(current, last),
                boards.stream().map(directory::byId).flatMap(Optional::stream).filter(BoardEntry::listsRecommends)
                        .map(BoardEntry::id).collect(Collectors.toUnmodifiableSet()));
        return new Kept(listed, found.stream().map(ArticleSummary::getAuthorId).toList());
    }

    /** From the boards' kept post counts: PostgreSQL plans a count over all boards for far longer than it runs. */
    private int lastPage(List<Long> boards) {
        int total = counts.together(boards, MOST, (some, most) -> summaries.findBoardOfPosts(some, Limit.of(most)));
        return Math.max(1, (total + ROWS - 1) / ROWS);
    }
}
