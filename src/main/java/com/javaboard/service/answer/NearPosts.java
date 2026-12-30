package com.javaboard.service.answer;

import com.javaboard.domain.board.ArticleSummary;
import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.ArticleListView;
import com.javaboard.dto.board.ArticleSearch;
import com.javaboard.repository.board.ArticleSummaryRepository;
import com.javaboard.service.ai.AiChat;
import com.javaboard.service.ai.AiEmbedding;
import com.javaboard.service.ai.SentText;
import com.javaboard.service.board.ArticleQueryService;
import com.javaboard.service.common.RecentCache;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Posts that mean about what a search says, though in other words ("8TB 하드" and "8테라 HDD"): under the list's own
 * conditions, nearest first. Nothing where the site has no {@link PostVectors} or the board's are not made.
 */
@Component
class NearPosts {

    static final int MAX = 15;
    /** The nearest of the board, before the list's conditions leave some out; more only when too few are left. */
    private static final int LOOKED_AT = 300;
    private static final int LOOKED_FURTHER = 5000;
    private static final Logger log = LoggerFactory.getLogger(NearPosts.class);

    /** @param nearness by post id ({@link PostVectors#nearest}) */
    record Near(ArticleListView list, Map<Long, Double> nearness) {
    }

    private final PostVectors vectors;
    private final AnswerBoards boards;
    private final AiEmbedding embedding;
    private final ArticleSummaryRepository summaries;
    private final ArticleQueryService articles;
    /** What was searched lately: the same words are not paid for again. */
    private final RecentCache<String, float[]> meanings = new RecentCache<>(200, Duration.ofMinutes(10));

    NearPosts(PostVectors vectors, AnswerBoards boards, AiEmbedding embedding, ArticleSummaryRepository summaries, ArticleQueryService articles) {
        this.vectors = vectors;
        this.boards = boards;
        this.embedding = embedding;
        this.summaries = summaries;
        this.articles = articles;
    }

    /** Whether this board's posts can be found so. */
    boolean ready(Board board) {
        return vectors.ready() && embedding.configured() && boards.ids().contains(board.getId());
    }

    /** Waits for the service that makes the numbers; without its answer the search's words are all there is. */
    Optional<Near> of(Board board, ArticleSearch search, Long viewerId) {
        if (!ready(board)) {
            return Optional.empty();
        }
        try {
            var words = search.query();
            var meaning = meanings.get(words).orElse(null);
            if (meaning == null) {
                meaning = embedding.of(List.of(SentText.withoutPersonalData(words))).getFirst();
                meanings.put(words, meaning);
            }
            var near = vectors.nearest(board.getId(), embedding.model(), meaning, LOOKED_AT);
            var found = posts(board, search, near);
            if (found.size() < MAX && near.size() == LOOKED_AT) {
                near = vectors.nearest(board.getId(), embedding.model(), meaning, LOOKED_FURTHER);
                found = posts(board, search, near);
            }
            return found.isEmpty() ? Optional.empty() : Optional.of(new Near(articles.view(board, new PageImpl<>(found, PageRequest.of(0, MAX), found.size()), viewerId), near));
        } catch (AiChat.Unavailable | AiChat.Refused | DataAccessException e) {
            log.warn("Posts were found by words alone: {}", e.toString());
            return Optional.empty();
        }
    }

    private List<ArticleSummary> posts(Board board, ArticleSearch search, Map<Long, Double> near) {
        if (near.isEmpty()) {
            return List.of();
        }
        Specification<ArticleSummary> where = (root, query, cb) -> cb.and(cb.equal(root.get("board"), board),
                root.get("id").in(near.keySet()), cb.isFalse(root.get("secret")));
        return summaries.findAll(where.and(search.narrowing())).stream()
                .sorted(Comparator.comparing((ArticleSummary post) -> near.get(post.getId())).reversed()).limit(MAX).toList();
    }
}
