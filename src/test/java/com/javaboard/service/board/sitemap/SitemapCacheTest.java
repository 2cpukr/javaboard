package com.javaboard.service.board.sitemap;

import com.javaboard.domain.board.ListScope;
import com.javaboard.dto.board.BoardMenu;
import com.javaboard.repository.board.ArticleSummaryRepository;
import com.javaboard.repository.board.BoardEntry;
import com.javaboard.repository.board.SitemapPostRepository;
import com.javaboard.repository.board.SitemapPostRepository.SitemapPost;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.board.BoardDirectory;
import com.javaboard.service.board.skin.BoardSkin;
import com.javaboard.service.board.skin.BoardSkins;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** What the sitemap reads from the database, and how often, however large the site is. */
class SitemapCacheTest {

    private static final String SITE = "https://example.com";
    private static final Duration DAY = Duration.ofDays(1);

    private final BoardAccess access = mock(BoardAccess.class);
    private final BoardDirectory directory = mock(BoardDirectory.class);
    private final ArticleSummaryRepository summaries = mock(ArticleSummaryRepository.class);
    private final SitemapPostRepository posts = mock(SitemapPostRepository.class);

    @BeforeEach
    void twoBoardsAndThreeFiles() {
        for (long id : new long[]{1, 2}) {
            when(directory.byId(id)).thenReturn(Optional.of(new BoardEntry(id, "b" + id, "게시판", ListScope.ALL, true, 1L,
                    "그룹", true, false, false, "basic", false, false, false, false)));
        }
        visitorsRead(1, 2);
        when(summaries.findLastId()).thenReturn(Optional.of(25_000L));
        when(posts.findRange(anyLong(), anyLong(), any())).thenReturn(List.of());
        when(posts.findRange(eq(0L), eq(10_000L), any())).thenReturn(List.of(
                new SitemapPost(7L, 1L, Instant.parse("2026-01-02T03:04:05Z")),
                new SitemapPost(8L, 2L, Instant.parse("2025-01-02T03:04:05Z"))));
    }

    private void visitorsRead(long... boards) {
        var items = Arrays.stream(boards).mapToObj(id -> new BoardMenu.Item(id, "b" + id, "게시판", true)).toList();
        when(access.readable(null)).thenReturn(List.of(new BoardMenu(1L, "그룹", items)));
    }

    private Sitemap sitemap(Duration boardsKept, Duration newKept, Duration oldKept) {
        var basic = mock(BoardSkin.class, CALLS_REAL_METHODS);
        when(basic.id()).thenReturn("basic");
        return new Sitemap(access, directory, new BoardSkins(List.of(basic)), List.of(), summaries, posts, List.of(),
                boardsKept, newKept, oldKept);
    }

    @Test
    void theIndexReadsNoPosts() {
        assertThat(sitemap(DAY, DAY, DAY).index(SITE)).contains("<loc>https://example.com/sitemap-boards.xml</loc>",
                "/sitemap-posts-0.xml", "/sitemap-posts-1.xml", "/sitemap-posts-2.xml").doesNotContain("posts-3", "lastmod");
        verify(posts, never()).findRange(anyLong(), anyLong(), any());
    }

    @Test
    void aFileIsReadOnceAndTheIndexThenKnowsIt() {
        var sitemap = sitemap(DAY, DAY, DAY);
        for (int i = 0; i < 5; i++) {
            assertThat(sitemap.posts(SITE, 0)).hasValueSatisfying(xml -> assertThat(xml)
                    .contains("<loc>https://example.com/boards/b1/7</loc><lastmod>2026-01-02T03:04:05Z</lastmod>", "/boards/b2/8<"));
            sitemap.posts(SITE, 1);
        }
        // Another address of the site is written from the same copy, not read again.
        assertThat(sitemap.posts("https://www.example.com", 0)).hasValueSatisfying(xml ->
                assertThat(xml).contains("https://www.example.com/boards/b1/7"));
        verify(posts, times(2)).findRange(anyLong(), anyLong(), any());
        verify(summaries, times(1)).findLastId();
        assertThat(sitemap.index(SITE)).contains("/sitemap-posts-0.xml</loc><lastmod>2026-01-02T03:04:05Z</lastmod>",
                "/sitemap-posts-2.xml").as("a file known to be empty is not listed").doesNotContain("posts-1.xml");
    }

    @Test
    void onlyTheLastFileIsReadAgainSoon() {
        var sitemap = sitemap(DAY, Duration.ZERO, DAY);
        for (int i = 0; i < 3; i++) {
            sitemap.posts(SITE, 0);
            sitemap.posts(SITE, 2);
        }
        verify(posts, times(1)).findRange(eq(0L), eq(10_000L), any());
        verify(posts, times(3)).findRange(eq(20_000L), eq(30_000L), any());
    }

    @Test
    void aBoardClosedToVisitorsLeavesTheKeptFiles() {
        var sitemap = sitemap(Duration.ZERO, DAY, DAY);
        sitemap.posts(SITE, 0);
        visitorsRead(1);
        when(posts.findRange(eq(0L), eq(10_000L), any())).thenReturn(List.of(new SitemapPost(7L, 1L, Instant.EPOCH)));
        assertThat(sitemap.posts(SITE, 0)).hasValueSatisfying(xml -> assertThat(xml).contains("/b1/7").doesNotContain("/b2/8"));

        when(access.readable(null)).thenReturn(List.of());
        assertThat(sitemap.posts(SITE, 0)).as("no board is open").isEmpty();
        assertThat(sitemap.index(SITE)).contains("sitemap-boards.xml").doesNotContain("sitemap-posts");
    }

    @Test
    void aFileThatDoesNotExistReadsNothing() {
        assertThat(sitemap(DAY, DAY, DAY).posts(SITE, 3)).isEmpty();
        verify(posts, never()).findRange(anyLong(), anyLong(), any());
    }

    @Test
    void theSiteAddressCannotBreakTheXml() {
        assertThat(sitemap(DAY, DAY, DAY).index("https://a&b<c>")).contains("https://a&amp;b&lt;c&gt;/sitemap-boards.xml");
    }
}
