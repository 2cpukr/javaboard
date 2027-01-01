package com.javaboard.service.adcheck;

import com.javaboard.domain.board.ArticleComment;
import com.javaboard.domain.report.ReportTarget;
import com.javaboard.repository.board.ArticleCommentRepository;
import com.javaboard.service.report.AiReports;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Comments, while {@link AdCheckSettings#comments} is on. Not looked at: secret ones and those under a secret post, the
 * site's own, those of {@link TrustedWriters}, and a comment the AI reported before.
 */
@Component
class CommentSource implements AdSource {

    private final ArticleCommentRepository comments;
    private final AiReports reports;
    private final TrustedWriters trusted;
    private final PhotosToCheck photos;
    private final AdCheckSettings settings;

    CommentSource(ArticleCommentRepository comments, AiReports reports, TrustedWriters trusted, PhotosToCheck photos,
                  AdCheckSettings settings) {
        this.comments = comments;
        this.reports = reports;
        this.trusted = trusted;
        this.photos = photos;
        this.settings = settings;
    }

    @Override
    public ReportTarget target() {
        return ReportTarget.COMMENT;
    }

    @Override
    public Optional<Asked> read(Long id) {
        return comments.findById(id).filter(this::looksAt).map(this::asked);
    }

    @Override
    public Optional<Asked> lock(Long id, Asked before) {
        return comments.lockOne(before.boardId(), before.articleId(), id).filter(this::looksAt).map(this::asked);
    }

    @Override
    public void report(Long id, AdVerdict found, boolean close) {
        reports.commentAdvertisement(id, found.score(), found.reason(), found.inPhoto(), close);
    }

    private Asked asked(ArticleComment comment) {
        var article = comment.getArticle();
        return new Asked(article.getBoard().getId(), article.getId(), PostToCheck.of(comment), photos.of(comment));
    }

    private boolean looksAt(ArticleComment comment) {
        var article = comment.getArticle();
        var board = article.getBoard();
        return settings.comments() && board.findsAds() && !comment.isDeleted() && !comment.isSecret() && !article.isSecret()
                && !comment.isNote() && comment.getSiteWriter() == null
                && !reports.has(ReportTarget.COMMENT, comment.getId()) && !trusted.include(board.getId(), comment.getAuthorId());
    }
}
