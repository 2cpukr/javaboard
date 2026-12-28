package com.javaboard.repository.board;

import com.javaboard.controller.board.BoardWebTest;
import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.ArticleComment;
import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.ArticleSearch;
import com.javaboard.dto.common.SearchWords;
import com.javaboard.support.SqlLog;
import com.javaboard.support.WithSqlCounts;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Whichever way a search is read, its pages and counts are the same, also with a word too short for the text indexes.
 * Every page of a relevance search is the matching slice of all results sorted by score, then newest, also where a page
 * passes from posts with the word in their title to those with it in their content and to those found only by a comment.
 * Usernames start with "srank-".
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@WithSqlCounts
class ArticleSearchRepositoryTest extends BoardWebTest {

    private static final int POSTS = 48;
    private static final Duration TIME = Duration.ofSeconds(5);

    /** What a seeded post holds: the words in its title, content and comment, each a set of bits of {@link #WORDS}. */
    private record Post(long id, int title, int content, int comment) {

        /** Whether each of these words is somewhere. */
        private boolean has(int words) {
            return ((title | content | comment) & words) == words;
        }

        private int score(int words) {
            return Integer.bitCount(title & words) * ArticleSearchRepository.TITLE_WEIGHT
                    + Integer.bitCount(content & words) * ArticleSearchRepository.CONTENT_WEIGHT;
        }
    }

    private static final List<String> WORDS = List.of("랭크하나", "랭크둘째", "r7");
    /** The last of them is too short for the indexes. */
    private static final int SHORT = 0b100;
    /** The words searched for; the short one alone as an administrator may. */
    private static final int[] SEARCHES = {0b001, 0b011, 0b101, 0b111, SHORT};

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
                int title = (i % 4 == 0 ? i / 4 % 4 : 0) | (i % 6 == 0 ? SHORT : 0);
                int content = (i % 3 == 0 ? i / 3 % 4 : 0) | (i % 7 == 0 ? SHORT : 0);
                int comment = i % 5 * 7 % 4 | (i % 4 == 1 ? SHORT : 0);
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
        return String.join(" ", wordsOf(bits));
    }

    private static List<String> wordsOf(int bits) {
        return IntStream.range(0, WORDS.size()).filter(word -> (bits >> word & 1) == 1).mapToObj(WORDS::get).toList();
    }

    /** As the site runs it, reading so few posts first that a page is often not among them, and with every word a common one. */
    private List<ArticleSearchRepository> repositories() {
        return List.of(search, new ArticleSearchRepository(entityManager, TIME, 0, 1_000),
                new ArticleSearchRepository(entityManager, TIME, 0, 2));
    }

    private PostSearch searchFor(int words) {
        return new PostSearch(ArticleSearch.Field.ALL, new SearchWords(wordsOf(words)), 3, null, false, List.of(board.getId()),
                (root, query, cb) -> cb.conjunction(), List.of());
    }

    private List<Long> found(int words, Comparator<Post> order) {
        return posts.stream().filter(post -> post.has(words)).sorted(order.thenComparing(Post::id, Comparator.reverseOrder()))
                .map(Post::id).toList();
    }

    /** Newest first; as {@link #found} puts them after any order. */
    private static int alike(Post one, Post other) {
        return 0;
    }

    @Test
    void everyPageIsTheSliceOfTheWholeOrder() {
        for (int words : SEARCHES) {
            var expected = found(words, Comparator.comparingInt((Post post) -> post.score(words)).reversed());
            assertThat(expected).as("some posts of every kind").hasSizeGreaterThan(10);
            for (var repository : repositories()) {
                var plain = searchFor(words);
                everyPage(expected, List.of((long) expected.size()),
                        (matching, offset, size) -> repository.relevant(plain, matching, offset, size));
                if ((words & SHORT) == 0 || words == SHORT) {
                    everyPage(expected, List.of(Long.MAX_VALUE),
                            (matching, offset, size) -> repository.relevant(plain, matching, offset, size));
                }
                var narrowed = search.narrowed(plain);
                assertThat(narrowed.found()).containsOnlyKeys(expected);
                everyPage(expected, List.of((long) expected.size(), Long.MAX_VALUE),
                        (matching, offset, size) -> repository.relevant(narrowed, matching, offset, size));
            }
        }
    }

    /** A score for all of them would have the database read every one for the short word. */
    @Test
    void manyPostsWithAShortWordComeWithAllWordsInTheirTitleFirstThenTheNewest() {
        for (int words : new int[] {0b101, 0b111}) {
            var expected = found(words, Comparator.comparingInt((Post post) -> (post.title() & words) == words ? post.score(words) : 0)
                    .reversed());
            for (var repository : repositories()) {
                everyPage(expected, List.of(Long.MAX_VALUE),
                        (matching, offset, size) -> repository.relevant(searchFor(words), matching, offset, size));
            }
        }
    }

    @Test
    void aPageInTheOrderOfTimeIsTheSameHoweverItIsRead() {
        for (int words : SEARCHES) {
            var expected = found(words, ArticleSearchRepositoryTest::alike);
            var plain = searchFor(words);
            for (var repository : repositories()) {
                // The posts are first posts, so the list's order is newest first too.
                for (var order : ArticleSearchRepository.PageOrder.values()) {
                    for (var asked : List.of(plain, repository.narrowed(plain))) {
                        everyPage(expected, List.of((long) expected.size(), Long.MAX_VALUE),
                                (matching, offset, size) -> repository.page(asked, order, matching, offset, size));
                    }
                }
            }
        }
    }

    @Test
    void countsStopOnePastTheLimit() {
        for (int words : SEARCHES) {
            int all = found(words, ArticleSearchRepositoryTest::alike).size();
            var plain = searchFor(words);
            for (var asked : List.of(plain, search.narrowed(plain))) {
                for (int limit = 1; limit <= all + 1; limit++) {
                    assertThat(search.count(asked, limit)).as("%s to %d", plain.words(), limit).isEqualTo(Math.min(all, limit + 1));
                    assertThat(search.count(asked, limit, true)).as("%s to %d, at once", plain.words(), limit)
                            .isEqualTo(Math.min(all, limit + 1));
                }
                assertThat(search.count(asked, 0)).as("no limit").isEqualTo(all);
                assertThat(search.countByBoard(asked)).isEqualTo(Map.of(board.getId(), (long) all));
                assertThat(search.count(asked.on(-1L), 9)).as("another board").isZero();
            }
        }
    }

    /** Two reads tell the posts alone from those with comments; a board with few posts needs only the second. */
    @Test
    void aBoardWithFewPostsIsCountedInOneRead() throws Exception {
        var plain = searchFor(0b001);
        assertThat(SqlLog.during(() -> search.count(plain, POSTS))).hasSize(2);
        assertThat(SqlLog.during(() -> search.count(plain, POSTS, true))).hasSize(1);
        assertThat(search.posts(board.getId(), POSTS)).isEqualTo(POSTS);
        assertThat(search.posts(board.getId(), POSTS - 5)).as("no further than one past the limit").isEqualTo(POSTS - 4);
    }

    /** The database reads for a short word in every post with the others: once, not for each count and page. */
    @Test
    void postsWithAShortWordAreLookedUpOnceWhenTheyAreFewThoughEveryLongWordIsCommon() {
        var plain = searchFor(0b101);
        var few = found(0b101, ArticleSearchRepositoryTest::alike);
        long withTheLongWord = found(0b001, ArticleSearchRepositoryTest::alike).size();
        assertThat(withTheLongWord).isGreaterThan(few.size());
        assertThat(new ArticleSearchRepository(entityManager, TIME, 0, few.size() + 1).narrowed(plain).found()).containsOnlyKeys(few);
        assertThat(new ArticleSearchRepository(entityManager, TIME, 0, few.size()).narrowed(plain).found()).as("too many").isNull();
    }

    /** One page of a search: how many match as far as known, how many posts to skip, how many to give. */
    private interface PageOf {

        List<FoundPost> posts(long matching, int offset, int size);
    }

    private static void everyPage(List<Long> expected, List<Long> counted, PageOf page) {
        for (int size : new int[] {1, 4, 7, 100}) {
            for (int offset = 0; offset <= expected.size() + size; offset += size) {
                for (long matching : counted) {
                    assertThat(page.posts(matching, offset, size).stream().map(FoundPost::id).toList()).as("%d from %d of %d", size, offset, matching)
                            .isEqualTo(expected.stream().skip(offset).limit(size).toList());
                }
            }
        }
    }
}
