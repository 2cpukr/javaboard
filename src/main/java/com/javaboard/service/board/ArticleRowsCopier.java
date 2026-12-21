package com.javaboard.service.board;

import com.javaboard.service.board.comment.CommentMedia;
import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.ArticleComment;
import com.javaboard.repository.board.ArticleCommentRepository;
import com.javaboard.repository.board.ArticleVoteRepository;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;

/** The board module's rows of a post copied onto its copy ({@link ArticleCopyService}): members' votes and comments (with their photos). */
@Component
@Transactional(propagation = Propagation.MANDATORY)
class ArticleRowsCopier {

    private final ArticleCommentRepository comments;
    private final CommentMedia media;
    private final ArticleVoteRepository votes;
    private final EntityManager entityManager;

    ArticleRowsCopier(ArticleCommentRepository comments, ArticleVoteRepository votes, EntityManager entityManager,
                      CommentMedia media) {
        this.media = media;
        this.comments = comments;
        this.votes = votes;
        this.entityManager = entityManager;
    }

    /** Votes with their times; comments in their order, each reply under the copy of its parent (parents come first). */
    void copy(Article source, Article copy) {
        var sourceBoardId = source.getBoard().getId();
        var sourceId = source.getId();
        for (var vote : votes.findAllOf(sourceBoardId, sourceId)) {
            votes.save(vote.copyTo(copy.getBoard().getId(), copy.getId()));
        }
        var copies = new HashMap<Long, ArticleComment>();
        var originals = comments.findByArticle(sourceBoardId, sourceId);
        for (var comment : originals) {
            var parent = comment.getParentId() == null ? null : copies.get(comment.getParentId());
            var copied = comment.copyTo(copy, parent);
            if (comment.getImageId() != null) {
                copied.attach(media.duplicate(comment.getImageId(), copy.getBoard().getAttachments().imageWidth()), null);
            }
            copies.put(comment.getId(), comments.save(copied));
        }
        // The originals are only read: on a move the post and its comments are deleted right after (in bulk), and a
        // comment left in the persistence context would still point at the deleted post when the move is flushed.
        entityManager.flush();
        originals.forEach(entityManager::detach);
    }
}
