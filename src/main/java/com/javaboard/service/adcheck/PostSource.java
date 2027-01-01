package com.javaboard.service.adcheck;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.report.ReportTarget;
import com.javaboard.repository.board.ArticleRepository;
import com.javaboard.service.report.AiReports;
import org.springframework.stereotype.Component;

import java.util.Optional;

/** Posts. Not looked at: secret ones, those of {@link TrustedWriters}, and a post the AI reported before. */
@Component
class PostSource implements AdSource {

    private final ArticleRepository articles;
    private final AiReports reports;
    private final TrustedWriters trusted;
    private final PhotosToCheck photos;

    PostSource(ArticleRepository articles, AiReports reports, TrustedWriters trusted, PhotosToCheck photos) {
        this.articles = articles;
        this.reports = reports;
        this.trusted = trusted;
        this.photos = photos;
    }

    @Override
    public ReportTarget target() {
        return ReportTarget.ARTICLE;
    }

    @Override
    public Optional<Asked> read(Long id) {
        return articles.findById(id).filter(this::looksAt).map(this::asked);
    }

    @Override
    public Optional<Asked> lock(Long id, Asked before) {
        return articles.lockOnBoard(before.boardId(), id).filter(this::looksAt).map(this::asked);
    }

    @Override
    public void report(Long id, AdVerdict found, boolean close) {
        reports.advertisement(id, found.score(), found.reason(), found.inPhoto(), close);
    }

    private Asked asked(Article article) {
        return new Asked(article.getBoard().getId(), article.getId(), PostToCheck.of(article), photos.of(article));
    }

    private boolean looksAt(Article article) {
        var board = article.getBoard();
        return board.findsAds() && !article.isSecret() && !reports.has(ReportTarget.ARTICLE, article.getId())
                && !trusted.include(board.getId(), article.getAuthorId());
    }
}
