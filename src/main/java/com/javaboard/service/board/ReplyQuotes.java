package com.javaboard.service.board;

import com.javaboard.domain.board.Article;
import com.javaboard.domain.board.Board;
import com.javaboard.dto.board.BoardPermissions;
import com.javaboard.service.board.skin.SkinFields;
import com.javaboard.service.member.MemberDisplayNames;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.regex.Pattern;

/**
 * The post a reply is for, as text its writer may put under their own (the 원글 내용 넣기 button of the reply form,
 * {@code site-ui/quote-button.js}): plain words, with "[이미지]" where a picture was.
 */
@Service
public class ReplyQuotes {

    static final String HEAD = "\n\n----- 원글 -----\n";

    /** Where a reply's text goes over to what it quoted, on a text board (with the line above) or in the web editor. */
    private static final Pattern EARLIER =
            Pattern.compile("(?m)^(?:----- 원글 -----\\R)?.+ 님의 글 \\(\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}\\)$");

    private final ArticleReading reading;
    private final MemberDisplayNames names;
    private final SkinFields skinFields;
    private final DisplayTime displayTime;
    private final ArticleContentLimit limit;

    public ReplyQuotes(ArticleReading reading, MemberDisplayNames names, SkinFields skinFields, DisplayTime displayTime,
                       ArticleContentLimit limit) {
        this.reading = reading;
        this.names = names;
        this.skinFields = skinFields;
        this.displayTime = displayTime;
        this.limit = limit;
    }

    /**
     * The quote of {@code post}, without what it quoted itself; empty when there is nothing to offer: a secret post
     * (the reply may be open to all), or one whose text this member does not see now ({@link ArticleReading#showsText}).
     */
    @Transactional(readOnly = true)
    public String of(Board board, Article post, Long readerId, BoardPermissions permissions) {
        if (post.isSecret() || !reading.showsText(board, post, readerId, permissions)) {
            return "";
        }
        var text = own(post.getContent().replace("\r\n", "\n"));
        if (text.isEmpty()) {
            return "";
        }
        var author = ArticleQueryService.author(skinFields, board, post,
                names.authors(Collections.singletonList(post.getAuthorId())));
        return limit.quoted(HEAD + author.name() + " 님의 글 (" + displayTime.formatMinutes(post.getCreatedAt()) + ")\n\n", text);
    }

    private static String own(String text) {
        var earlier = EARLIER.matcher(text);
        var own = earlier.find() ? text.substring(0, earlier.start()).strip() : "";
        return own.isEmpty() ? text.strip() : own;
    }
}
