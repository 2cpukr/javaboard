package com.javaboard.repository.board;

import com.javaboard.domain.board.Article;
import com.javaboard.dto.board.ArticleSearch;
import com.javaboard.dto.common.SearchWords;
import org.springframework.data.jpa.domain.Specification;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * What one post search (board search or site search) looks for, as conditions for {@link ArticleSearchRepository}. The
 * same posts can be found two ways: by the text indexes ({@link #indexed}), or by reading posts one after another
 * ({@link #reading}), which is the quicker one when most of a few posts read will match.
 *
 * @param field     where the words are looked for; {@code AUTHOR}: {@code scope} already names the author, no words
 * @param words     every one of them must be found
 * @param shortest  the fewest letters of a word the text indexes find ({@code BigramSearch.minWordLength}); a shorter one is
 *                  only looked for in the posts found with the others. Without one that is long enough every post is read
 *                  (the site refuses such a search, an administrator's list of a board does not)
 * @param viewerId  whose own secret comments count ({@code null}: nobody's)
 * @param moderator every secret comment counts
 * @param boardIds  the boards searched
 * @param scope     what else a post must be, e.g. one the viewer may see
 * @param hidden    posts with one of these words are left out
 * @param found     the posts it finds (id → board), when one of its words is rare and they were looked up already
 *                  ({@code ArticleSearchRepository.narrowed}); {@code null}: not known
 */
public record PostSearch(ArticleSearch.Field field, SearchWords words, int shortest, Long viewerId, boolean moderator,
                         Collection<Long> boardIds, Specification<Article> scope, Collection<String> hidden,
                         Map<Long, Long> found) {

    public PostSearch(ArticleSearch.Field field, SearchWords words, int shortest, Long viewerId, boolean moderator,
                      Collection<Long> boardIds, Specification<Article> scope, Collection<String> hidden) {
        this(field, words, shortest, viewerId, moderator, boardIds, scope, hidden, null);
    }

    /** The same search on one of its boards. */
    public PostSearch on(Long board) {
        return new PostSearch(field, words, shortest, viewerId, moderator, List.of(board), scope, hidden, found == null ? null
                : found.entrySet().stream().filter(post -> post.getValue().equals(board))
                .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, Map.Entry::getValue)));
    }

    /** The same search for these words only. */
    PostSearch only(SearchWords some) {
        return new PostSearch(field, some, shortest, viewerId, moderator, boardIds, scope, hidden);
    }

    PostSearch withFound(Map<Long, Long> posts) {
        return new PostSearch(field, words, shortest, viewerId, moderator, boardIds, scope, hidden, posts);
    }

    boolean byAuthor() {
        return field == ArticleSearch.Field.AUTHOR;
    }

    /** The words the posts are found with: those the text indexes find, or all of them when there is none. */
    SearchWords indexedWords() {
        var indexed = words.from(shortest);
        return indexed.isEmpty() ? words : indexed;
    }

    /** The words then looked for in those posts, which no index finds. */
    SearchWords shortWords() {
        return words.under(words.from(shortest).isEmpty() ? 0 : shortest);
    }

    /** The posts with every word in {@code in}, by the text indexes; when they are known already, those. */
    Specification<Article> indexed(ArticleSearch.Field in) {
        if (found != null) {
            return among(found.keySet());
        }
        if (byAuthor()) {
            return allowed().and(ArticleTextMatch.noneOf(hidden));
        }
        var indexed = allowed().and(ArticleTextMatch.of(in, indexedWords(), viewerId, moderator, boardIds, hidden));
        return shortWords().isEmpty() ? indexed
                : indexed.and(ArticleTextMatch.reading(in, shortWords(), viewerId, moderator));
    }

    /** Those of these posts that are on the boards and have every word. */
    Specification<Article> readingOnly(Collection<Long> posts) {
        return among(posts).and(ArticleTextMatch.reading(field, words, viewerId, moderator));
    }

    private Specification<Article> among(Collection<Long> posts) {
        return onBoards().and((root, query, cb) -> root.get("id").in(posts));
    }

    /** The posts with every word in {@code in}, found by reading them. */
    Specification<Article> reading(ArticleSearch.Field in) {
        return allowed().and(ArticleTextMatch.reading(in, words, viewerId, moderator)).and(ArticleTextMatch.noneOf(hidden));
    }

    /** Every post on the boards the search may find, whatever its text. */
    private Specification<Article> allowed() {
        return onBoards().and(scope);
    }

    Specification<Article> onBoards() {
        return (root, query, cb) -> boardIds.size() == 1 ? cb.equal(root.get("board").get("id"), boardIds.iterator().next())
                : root.get("board").get("id").in(boardIds);
    }
}
