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
 * posts are on their boards' lists, and so are those the AI keeps closed as advertisements ({@code AiHeld}). What visitors see is kept a few seconds ({@link VisitorCache}), and so is what
 * members who may list the same boards see ({@link RecentPages}). A 중고장터 a member narrowed to "일반판매" is here without its sellers' posts too
 * ({@link GeneralPosts}).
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
    private final GeneralPosts generalPosts;

    public RecentPosts(BoardAccess access, BoardDirectory directory, ArticleSummaryRepository summaries,
                       ArticleQueryService articles, VisitorCache visitorCache, RecentPages pages,
                       BoardPostCounts counts, GeneralPosts generalPosts) {
        this.generalPosts = generalPosts;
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
        var narrowed = generalPosts.narrowed(authentication, boards);
        var kept = viewerId == null ? visitorCache.get("recent", () -> read(boards, narrowed, asked), boards, asked)
                : pages.get(boards, narrowed, asked, () -> read(boards, narrowed, asked));
        return kept.forViewer(viewerId);
    }

    /** The page links from the first page, under the first posts of them on a phone's home page. */
    @Transactional(readOnly = true)
    public PageNavigation navigation(Authentication authentication) {
        var boards = boards(authentication);
        if (boards.isEmpty()) {
            return Listed.NONE.navigation();
        }
        var narrowed = generalPosts.narrowed(authentication, boards);
        // The posts of narrowed boards are counted in the database: kept like the pages, as page 0.
        return PageNavigation.of(1, narrowed.isEmpty() ? lastPage(boards, narrowed)
                : pages.get(boards, narrowed, 0, () -> lastPage(boards, narrowed)));
    }

    private List<Long> boards(Authentication authentication) {
        return access.menu(authentication).stream().flatMap(group -> group.boards().stream())
                .filter(BoardMenu.Item::everyPost).map(BoardMenu.Item::id).toList();
    }

    private Kept read(List<Long> boards, Set<Long> narrowed, int page) {
        // The first page is read first: when it is not full it holds every post, so they need no count.
        var first = page == 1 ? newest(boards, narrowed, 1) : null;
        int last = first != null && first.size() < ROWS ? 1 : lastPage(boards, narrowed);
        int current = Math.min(page, last);
        var found = first != null ? first : newest(boards, narrowed, current);
        if (found.isEmpty() && current > 1) {
            // The kept counts were too high: past the end the last page is shown, so they are counted again.
            boards.forEach(counts::forget);
            last = lastPage(boards, narrowed);
            current = Math.min(page, last);
            found = newest(boards, narrowed, current);
        }
        var listed = new Listed(articles.withBoards(found), PageNavigation.of(current, last),
                boards.stream().map(directory::byId).flatMap(Optional::stream).filter(BoardEntry::listsRecommends)
                        .map(BoardEntry::id).collect(Collectors.toUnmodifiableSet()));
        return new Kept(listed, found.stream().map(ArticleSummary::getAuthorId).toList());
    }

    private List<ArticleSummary> newest(List<Long> boards, Set<Long> narrowed, int page) {
        var request = PageRequest.of(page - 1, ROWS);
        return narrowed.isEmpty() ? summaries.findNewest(boards, request) : generalPosts.page(boards, narrowed, request);
    }

    /**
     * From the boards' kept post counts: PostgreSQL plans a count over all boards for far longer than it runs. Narrowed
     * boards are counted only when the others do not fill every page, and so are the posts the AI keeps closed, which
     * the kept counts include.
     */
    private int lastPage(List<Long> boards, Set<Long> narrowed) {
        var whole = boards.stream().filter(id -> !narrowed.contains(id)).toList();
        int total = counts.together(whole, MOST, (some, most) -> summaries.findBoardOfPosts(some, Limit.of(most)));
        if (total < MOST && total > 0) {
            total = (int) Math.max(0, total - summaries.countHeld(whole));
        }
        if (total < MOST && !narrowed.isEmpty()) {
            total = (int) Math.min(MOST, total + generalPosts.count(narrowed));
        }
        return Math.max(1, (total + ROWS - 1) / ROWS);
    }
}
