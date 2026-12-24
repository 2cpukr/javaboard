package com.javaboard.service.editor;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.ContentFormat;
import com.javaboard.repository.editor.EditorImageRepository;
import com.javaboard.service.board.ArticleBodyRenderer;
import org.springframework.stereotype.Component;

import java.util.stream.Collectors;

/**
 * The HTML of an editor post for its page: the stored document checked again against the features allowed now, with
 * only the post's own images (one query) at most the board's width.
 */
@Component
public class EditorBodyRenderer implements ArticleBodyRenderer {

    private final RichDocuments documents;
    private final EditorImageRepository images;

    public EditorBodyRenderer(RichDocuments documents, EditorImageRepository images) {
        this.documents = documents;
        this.images = images;
    }

    private static boolean written(Article article) {
        return article.getContentFormat() == ContentFormat.RICH && article.getContentDoc() != null;
    }

    @Override
    public String textOutsideQuotes(Article article) {
        return written(article) ? documents.textOutsideQuotes(article.getContentDoc()) : null;
    }

    @Override
    public String html(Board board, Article article) {
        if (!written(article)) {
            return null;
        }
        var shown = images.findByArticleId(article.getId()).stream().map(image -> EditorImageService.view(board, image))
                .collect(Collectors.toMap(view -> view.id(),
                        view -> new RenderContext.ImageView(view.url(), view.width(), view.height())));
        return documents.render(article.getContentDoc(), new RenderContext(shown));
    }
}
