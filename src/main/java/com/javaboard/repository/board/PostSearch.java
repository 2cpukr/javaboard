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
 * @param field      where the words are looked for; {@code AUTHOR}: {@code scope} already names the author, no words
 * @param viewerId   whose own secret comments count ({@code null}: nobody's)
 * @param moderator  every secret comment counts
 * @param boardIds   the boards searched
 * @param scope      what else a post must be, e.g. one the viewer may see
 * @param hidden     posts with one of these words are left out
 * @param candidates when one of the words is rare: every post this search would find for that word alone (id → board),
 *                   so all the others are looked for only in these; {@code null}: not known
 */
public record PostSearch(ArticleSearch.Field field, SearchWords words, Long viewerId, boolean moderator,
                         Collection<Long> boardIds, Specification<Article> scope, Collection<String> hidden,
                         Map<Long, Long> candidates) {

    public PostSearch(ArticleSearch.Field field, SearchWords words, Long viewerId, boolean moderator,
                      Collection<Long> boardIds, Specification<Article> scope, Collection<String> hidden) {
        this(field, words, viewerId, moderator, boardIds, scope, hidden, null);
    }

    /** The same search on one of its boards. */
    public PostSearch on(Long board) {
        return new PostSearch(field, words, viewerId, moderator, List.of(board), scope, hidden, candidates == null ? null
                : candidates.entrySet().stream().filter(post -> post.getValue().equals(board))
                .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, Map.Entry::getValue)));
    }

    /** The same search for these words only. */
    PostSearch only(SearchWords some) {
        return new PostSearch(field, some, viewerId, moderator, boardIds, scope, hidden);
    }

    PostSearch among(Map<Long, Long> posts) {
        return new PostSearch(field, words, viewerId, moderator, boardIds, scope, hidden, posts);
    }

    boolean byAuthor() {
        return field == ArticleSearch.Field.AUTHOR;
    }

    /** The candidates are the very posts found: there is no other word, or none of them. */
    boolean found() {
        return candidates != null && (words.words().size() == 1 || candidates.isEmpty());
    }

    /** The posts with every word in {@code in}: among the candidates, or by the text indexes. */
    Specification<Article> indexed(ArticleSearch.Field in) {
        if (byAuthor()) {
            return allowed().and(ArticleTextMatch.noneOf(hidden));
        }
        if (candidates == null) {
            return allowed().and(ArticleTextMatch.of(in, words, viewerId, moderator, boardIds, hidden));
        }
        Specification<Article> among = (root, query, cb) -> root.get("id").in(candidates.keySet());
        return found() && in == field ? onBoards().and(among)
                : onBoards().and(among).and(ArticleTextMatch.reading(in, words, viewerId, moderator));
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
