package com.javaboard.service.board.comment;

import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.ArticleComments;
import com.javaboard.repository.board.ArticleCommentRepository;
import com.javaboard.service.board.VisitorCache;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.function.Supplier;

/**
 * A post's comments as visitors (not signed in) see them: the same for all of them, so kept a few seconds
 * ({@link VisitorCache}), and only their number where a {@link VisitorCommentRule} keeps them for members.
 */
@Component
public class VisitorComments {

    private final VisitorCache cache;
    private final List<VisitorCommentRule> rules;
    private final ArticleCommentRepository comments;

    public VisitorComments(VisitorCache cache, List<VisitorCommentRule> rules, ArticleCommentRepository comments) {
        this.cache = cache;
        this.rules = rules;
        this.comments = comments;
    }

    ArticleComments page(Board board, Long articleId, int page, Supplier<ArticleComments> read) {
        return cache.get("comments", () -> hides(board, articleId)
                ? ArticleComments.forMembers((int) comments.countLiveOf(board.getId(), articleId)) : read.get(), articleId, page);
    }

    /** Whether the post's comments, and what they carry, are for signed-in members only. */
    boolean hides(Board board, Long articleId) {
        return rules.stream().anyMatch(rule -> rule.hides(board, articleId));
    }
}
