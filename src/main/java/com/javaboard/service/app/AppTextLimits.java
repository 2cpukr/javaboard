package com.javaboard.service.app;

import com.javaboard.service.board.ArticleContentLimit;
import com.javaboard.service.board.comment.CommentContentLimit;
import com.javaboard.service.member.NicknameLengthLimit;
import com.javaboard.service.message.MessageContentLimit;
import com.javaboard.service.searchlimit.BigramSearch;
import org.springframework.stereotype.Component;

/**
 * The site's text length limits as the app's start information gives them (post text, comment, message, nickname), and the
 * fewest letters a search word needs ({@link BigramSearch#minWordLength()}: 2 with two-letter search ready, else 3).
 */
@Component
public class AppTextLimits {

    /** Most characters of each kind of text, and the fewest letters of a search word. */
    public record Limits(int content, int comment, int message, int searchWord, int nickname) {
    }

    private final ArticleContentLimit article;
    private final CommentContentLimit comment;
    private final MessageContentLimit message;
    private final BigramSearch bigram;
    private final NicknameLengthLimit nickname;

    public AppTextLimits(ArticleContentLimit article, CommentContentLimit comment, MessageContentLimit message,
                         BigramSearch bigram, NicknameLengthLimit nickname) {
        this.nickname = nickname;
        this.article = article;
        this.comment = comment;
        this.message = message;
        this.bigram = bigram;
    }

    public Limits current() {
        return new Limits(article.maxLength(), comment.maxLength(), message.maxLength(), bigram.minWordLength(),
                nickname.maxLength());
    }
}
