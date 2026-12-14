package com.javaboard.service.app;

import com.javaboard.service.board.ArticleContentLimit;
import com.javaboard.service.board.CommentContentLimit;
import com.javaboard.service.message.MessageContentLimit;
import org.springframework.stereotype.Component;

/** The site's text length limits as the app's start information gives them (post text, comment, message). */
@Component
public class AppTextLimits {

    /** Most characters of each kind of text. */
    public record Limits(int content, int comment, int message) {
    }

    private final ArticleContentLimit article;
    private final CommentContentLimit comment;
    private final MessageContentLimit message;

    public AppTextLimits(ArticleContentLimit article, CommentContentLimit comment, MessageContentLimit message) {
        this.article = article;
        this.comment = comment;
        this.message = message;
    }

    public Limits current() {
        return new Limits(article.maxLength(), comment.maxLength(), message.maxLength());
    }
}
