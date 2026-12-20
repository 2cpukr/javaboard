package com.javaboard.dto.board;

import com.javaboard.dto.common.VisibleText;
import com.javaboard.service.board.LongEnough;
import com.javaboard.service.board.MinimumLengths;
import com.javaboard.service.wordfilter.NoBannedWords;
import com.javaboard.dto.common.PlainText;
import com.javaboard.service.board.CommentContentLimit;
import com.javaboard.service.board.WithinContentLimit;


/** The comment form under a post: a new comment, a reply ({@code parentId}) or an edit. */
public class CommentForm {

    @VisibleText(message = "댓글 내용을 입력하세요.")
    @LongEnough(MinimumLengths.Kind.COMMENT)
    @WithinContentLimit(limit = CommentContentLimit.class)
    @PlainText(multiline = true, message = "댓글에 입력할 수 없는 문자(제어 문자)가 들어 있습니다.")
    @NoBannedWords
    private String content;

    private Long parentId;

    /** Asked for by the author; counts only where the board lets authors choose ({@code SecretMode}). */
    private boolean secret;

    public boolean isSecret() { return secret; }
    public void setSecret(boolean secret) { this.secret = secret; }

    public String getContent() { return content; }
    public void setContent(String content) { this.content = content == null ? null : content.strip(); }
    public Long getParentId() { return parentId; }
    public void setParentId(Long parentId) { this.parentId = parentId; }
}
