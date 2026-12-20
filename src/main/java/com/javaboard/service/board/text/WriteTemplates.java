package com.javaboard.service.board.text;

import com.javaboard.domain.board.Board;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.board.ArticleRepository;
import com.javaboard.service.board.ArticleSavedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * A board's write template (V45) on new posts: the text box starts with it ({@link #startingContent}), and a new
 * first post whose text is still the template, untouched but for spaces and line breaks, is refused next to the text
 * box (409) and nothing is saved. Replies and edits are left alone.
 */
@Component
public class WriteTemplates {

    private final ArticleRepository articles;

    public WriteTemplates(ArticleRepository articles) {
        this.articles = articles;
    }

    /** What a new post's text box starts with on this board: the template while switched on, else empty. */
    public static String startingContent(Board board) {
        return board.isWriteTemplateEnabled() && board.getWriteTemplate() != null ? board.getWriteTemplate() : "";
    }

    /** Runs after the editor has set the post's text from its document. */
    @EventListener
    @Order(ArticleSavedEvent.TEXT_ORDER + 1)
    public void onArticleSaved(ArticleSavedEvent event) {
        var template = startingContent(event.board());
        if (!event.created() || template.isEmpty()) {
            return;
        }
        articles.findById(event.articleId()).filter(article -> article.isFirstPost()
                        && squeezed(article.getContent()).equals(squeezed(template)))
                .ifPresent(article -> {
                    throw new BusinessException(HttpStatus.CONFLICT, "content", "양식의 빈 곳을 채워 주세요.");
                });
    }

    private static String squeezed(String text) {
        return text == null ? "" : text.replaceAll("\\s+", "");
    }
}
