package com.javaboard.service.board.comment;

import com.javaboard.dto.board.BoardSummary;
import com.javaboard.dto.board.CommentView;
import org.springframework.stereotype.Component;

/**
 * What a comment form says beside "비밀글": who will read the comment once it is secret, as {@code SecretAccess} has it
 * for a comment written now. For templates: {@code @secretCommentNote}.
 */
@Component
public class SecretCommentNote {

    /**
     * @param ownPost whether whoever writes the comment wrote the post
     * @param to      the comment it answers, {@code null} for a comment on the post
     */
    public String readers(BoardSummary board, boolean ownPost, CommentView to) {
        var others = new StringBuilder();
        if (board.secretCommentsShared()) {
            if (!ownPost) {
                others.append("글쓴이, ");
            }
            if (to != null && !to.mine() && !to.byWriter() && !to.isBySite()) {
                others.append(to.author()).append("님, ");
            }
        }
        return "나와 " + others + "관리자만 봅니다";
    }
}
