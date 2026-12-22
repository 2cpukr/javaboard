package com.javaboard.repository.board;

import com.javaboard.domain.board.Article;
import com.javaboard.dto.board.ArticleSearch;
import com.javaboard.dto.common.SearchWords;
import org.springframework.data.jpa.domain.Specification;

import java.util.Collection;
import java.util.List;

/**
 * What one post search (board search or site search) looks for, as conditions for {@link ArticleSearchRepository}. The
 * same posts can be found two ways: by the text indexes ({@link #indexed}), or by reading posts one after another
 * ({@link #reading}), which is the quicker one when most of a few posts read will match.
 *
 * @param field     where the words are looked for; {@code AUTHOR}: {@code scope} already names the author, no words
 * @param viewerId  whose own secret comments count ({@code null}: nobody's)
 * @param moderator every secret comment counts
 * @param boardIds  the boards searched
 * @param scope     what else a post must be, e.g. one the viewer may see
 * @param hidden    posts with one of these words are left out
 * @param rarest    of several words, the one to look up in the indexes: the others are then only looked for in the posts
 *                  that have it; {@code null}: each word is looked up on its own
 */
public record PostSearch(ArticleSearch.Field field, SearchWords words, Long viewerId, boolean moderator,
                         Collection<Long> boardIds, Specification<Article> scope, Collection<String> hidden, String rarest) {

    public PostSearch(ArticleSearch.Field field, SearchWords words, Long viewerId, boolean moderator,
                      Collection<Long> boardIds, Specification<Article> scope, Collection<String> hidden) {
        this(field, words, viewerId, moderator, boardIds, scope, hidden, null);
    }

    /** The same search on other boards. */
    public PostSearch on(Collection<Long> boards) {
        return new PostSearch(field, words, viewerId, moderator, boards, scope, hidden, rarest);
    }

    /** The same search looking this word up first ({@code null}: every word). */
    public PostSearch withRarest(String word) {
        return new PostSearch(field, words, viewerId, moderator, boardIds, scope, hidden, word);
    }

    boolean byAuthor() {
        return field == ArticleSearch.Field.AUTHOR;
    }

    /** The posts with every word in {@code in}, found by the text indexes. */
    Specification<Article> indexed(ArticleSearch.Field in) {
        if (byAuthor()) {
            return allowed().and(ArticleTextMatch.noneOf(hidden));
        }
        if (rarest == null) {
            return allowed().and(ArticleTextMatch.of(in, words, viewerId, moderator, boardIds, hidden));
        }
        var others = new SearchWords(words.words().stream().filter(word -> !word.equals(rarest)).toList());
        return allowed().and(ArticleTextMatch.of(in, new SearchWords(List.of(rarest)), viewerId, moderator, boardIds, hidden))
                .and(ArticleTextMatch.reading(in, others, viewerId, moderator));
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
