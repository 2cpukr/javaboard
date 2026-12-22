package com.javaboard.repository.board;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.ArticleComment;
import com.javaboard.domain.board.Board;
import com.javaboard.dto.common.SearchWords;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Every page of a relevance search is the matching slice of all results sorted by score, then newest, also where a page
 * passes from posts found by their own text to posts found only by a comment. Usernames start with "srank-".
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

    @Test
    void everyPageIsTheSliceOfTheWholeOrder() {
        for (int words = 1; words <= 2; words++) {
            int searched = words;
            var expected = posts.stream().filter(post -> post.has(searched))
                    .sorted(Comparator.<Post>comparingInt(post -> post.score(searched)).thenComparingLong(Post::id).reversed())
                    .map(Post::id).toList();
            assertThat(expected).as("some posts of every kind").hasSizeGreaterThan(words == 1 ? 25 : 10);
            for (int size : new int[] {1, 4, 7, 100}) {
                for (int offset = 0; offset <= expected.size() + size; offset += size) {
                    for (long matching : new long[] {expected.size(), Long.MAX_VALUE}) {
                        assertThat(relevant(words, matching, offset, size))
                                .as("%d word(s), %d from %d of %d", words, size, offset, matching)
                                .isEqualTo(expected.stream().skip(offset).limit(size).toList());
                    }
                }
            }
        }
    }

    private List<Long> relevant(int count, long matching, int offset, int limit) {
        var words = new SearchWords(WORDS.subList(0, count));
        Specification<Article> scope = (root, query, cb) -> cb.equal(root.get("board").get("id"), board.getId());
        return search.findRelevant(scope, field -> ArticleTextMatch.of(field, words, null, false, List.of(board.getId()), List.of()),
                words, matching, offset, limit).stream().map(Article::getId).toList();
    }
}
