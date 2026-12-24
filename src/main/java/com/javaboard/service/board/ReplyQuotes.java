package com.javaboard.service.board;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.Board;
import com.javaboard.domain.board.ContentFormat;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.service.editor.RichDocuments;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.regex.Pattern;

/**
 * The post a reply is for, as text its writer may put under their own (the 원글 내용 가져오기 button of the reply form,
 * {@code site-ui/quote-button.js}): plain words, with "[이미지]" where a picture was.
 */
@Service
public class ReplyQuotes {

    static final String HEAD = "\n\n----- 원글 -----\n";

    private static final Pattern EARLIER = Pattern.compile("(?m)^----- 원글 -----$");

    private final ArticleReading reading;
    private final RichDocuments documents;
    private final ArticleContentLimit limit;

    public ReplyQuotes(ArticleReading reading, RichDocuments documents, ArticleContentLimit limit) {
        this.reading = reading;
        this.documents = documents;
        this.limit = limit;
    }

    /**
     * The quote of {@code post}, its words only (not who wrote it or when) and without what it quoted itself; empty
     * when there is nothing to offer: a secret post (the reply may be open to all), or one whose text this member does
     * not see now ({@link ArticleReading#showsText}).
     */
    @Transactional(readOnly = true)
    public String of(Board board, Article post, Long readerId, BoardPermissions permissions) {
        if (post.isSecret() || !reading.showsText(board, post, readerId, permissions)) {
            return "";
        }
        var text = own(post);
        return text.isEmpty() ? "" : limit.quoted(HEAD, text);
    }

    /** What the post says itself; all of it when it only quotes. */
    private String own(Article post) {
        var text = post.getContent().replace("\r\n", "\n").strip();
        if (post.getDepth() == 0) {
            return text;
        }
        // The web editor quotes in a block quote, a text box under a line.
        var own = post.getContentFormat() == ContentFormat.RICH ? documents.textOutsideQuotes(post.getContentDoc()) : text;
        var earlier = EARLIER.matcher(own);
        own = earlier.find() ? own.substring(0, earlier.start()).strip() : own;
        return own.isEmpty() ? text : own;
    }
}
