package com.javaboard.repository.board;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.ArticleComment;
import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.ArticleSearch;
import com.javaboard.dto.common.SearchWords;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Whichever way a search is read, its pages and counts are the same. Every page of a relevance search is the matching
 * slice of all results sorted by score, then newest, also where a page passes from posts with the word in their title to
 * those with it in their content and to those found only by a comment. Usernames start with "srank-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class ArticleSearchRepositoryTest extends BoardWebTest {

    private static final int POSTS = 48;

    /** What a seeded post holds: the words in its title, content and comment, each a set of bits of {@link #WORDS}. */
    private record Post(long id, int title, int content, int comment) {

        /** Whether each of the first {@code words} words is somewhere. */
        private boolean has(int words) {
            int all = (1 << words) - 1;
            return ((title | content | comment) & all) == all;
        }

        private int score(int words) {
            int all = (1 << words) - 1;
            return Integer.bitCount(title & all) * ArticleSearchRepository.TITLE_WEIGHT
                    + Integer.bitCount(content & all) * ArticleSearchRepository.CONTENT_WEIGHT;
        }
    }

    private static final List<String> WORDS = List.of("랭크하나", "랭크둘째");

    @Autowired
    private ArticleSearchRepository search;

    private Board board;
    private final List<Post> posts = new ArrayList<>();

    @BeforeAll
    void seed() {
        members(Map.of("srank-writer", "순위쓴이"));
        board = board(openGroup("srank_group", "순위 그룹"), "srank_open", "순위 공개", true);
        transactionTemplate.executeWithoutResult(status -> {
            var writer = userRepository.findByUsername("srank-writer").orElseThrow();
            for (int i = 0; i < POSTS; i++) {
                int title = i % 4 == 0 ? i / 4 % 4 : 0;
                int content = i % 3 == 0 ? i / 3 % 4 : 0;
                int comment = i % 5 * 7 % 4;
                var post = Article.post(board, writer, "제목 " + text(title), "본문 " + text(content), false);
                entityManager.persist(post);
                post.startThread();
                entityManager.persist(ArticleComment.on(post, writer, "댓글 " + text(comment)));
                // A second comment with the same words: the post is still listed once.
                entityManager.persist(ArticleComment.on(post, writer, "또 " + text(comment)));
                posts.add(new Post(post.getId(), title, content, comment));
            }
        });
    }

    private static String text(int bits) {
        return String.join(" ", Stream.of(0, 1).filter(word -> (bits >> word & 1) == 1).map(WORDS::get).toList());
    }

    /** As the site runs it, and reading so few posts first that a page is often not among them. */
    private List<ArticleSearchRepository> repositories() {
        return List.of(search, new ArticleSearchRepository(entityManager, 0));
    }

    private PostSearch search(ArticleSearch.Field field, int words) {
        return new PostSearch(field, new SearchWords(WORDS.subList(0, words)), null, false, List.of(board.getId()),
                (root, query, cb) -> cb.conjunction(), List.of());
    }

    @Test
    void everyPageIsTheSliceOfTheWholeOrder() {
        for (int words = 1; words <= 2; words++) {
            int searched = words;
            var expected = posts.stream().filter(post -> post.has(searched))
                    .sorted(Comparator.<Post>comparingInt(post -> post.score(searched)).thenComparingLong(Post::id).reversed())
                    .map(Post::id).toList();
            assertThat(expected).as("some posts of every kind").hasSizeGreaterThan(words == 1 ? 25 : 10);
            for (var repository : repositories()) {
                var plain = search(ArticleSearch.Field.ALL, searched);
                for (var asked : List.of(plain, repository.narrowed(plain))) {
                    everyPage(expected, (matching, offset, size) -> repository.relevant(asked, matching, offset, size));
                }
            }
        }
    }

    @Test
    void aPageInTheOrderOfTimeIsTheSameHoweverItIsRead() {
        for (int words = 1; words <= 2; words++) {
            int searched = words;
            var expected = posts.stream().filter(post -> post.has(searched)).map(Post::id).sorted(Comparator.reverseOrder()).toList();
            var plain = search(ArticleSearch.Field.ALL, words);
            for (var repository : repositories()) {
                // The posts are first posts, so the list's order is newest first too.
                for (var order : ArticleSearchRepository.PageOrder.values()) {
                    for (var asked : List.of(plain, repository.narrowed(plain))) {
                        everyPage(expected, (matching, offset, size) -> repository.page(asked, order, matching, offset, size));
                    }
                }
            }
        }
    }

    @Test
    void countsStopOnePastTheLimit() {
        for (int words = 1; words <= 2; words++) {
            int searched = words;
            int all = (int) posts.stream().filter(post -> post.has(searched)).count();
            var plain = search(ArticleSearch.Field.ALL, words);
            for (var asked : List.of(plain, search.narrowed(plain))) {
                for (int limit = 1; limit <= all + 1; limit++) {
                    assertThat(search.count(asked, limit)).as("%d words to %d", words, limit).isEqualTo(Math.min(all, limit + 1));
                }
                assertThat(search.count(asked, 0)).as("no limit").isEqualTo(all);
                assertThat(search.countByBoard(asked)).isEqualTo(Map.of(board.getId(), (long) all));
                assertThat(search.count(asked.on(-1L), 9)).as("another board").isZero();
            }
        }
    }

    /** One page of a search: how many match as far as known, how many posts to skip, how many to give. */
    private interface PageOf {

        List<Long> ids(long matching, int offset, int size);
    }

    private static void everyPage(List<Long> expected, PageOf page) {
        for (int size : new int[] {1, 4, 7, 100}) {
            for (int offset = 0; offset <= expected.size() + size; offset += size) {
                for (long matching : new long[] {expected.size(), Long.MAX_VALUE}) {
                    assertThat(page.ids(matching, offset, size)).as("%d from %d of %d", size, offset, matching)
                            .isEqualTo(expected.stream().skip(offset).limit(size).toList());
                }
            }
        }
    }
}
