package com.javaboard.controller.app.board;

import com.javaboard.exception.BusinessException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.service.board.BoardAccess;
import com.javaboard.service.qna.QnaAnswerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Choosing a Q&A answer in the app, with the web's rules (QnaController).
 * Boards of other skins answer 404.
 */
@RestController
@RequestMapping(value = "/api/v1/boards/{code}", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "App - Board skins", description = "회원 앱: 질문답변 채택")
public class AppQnaController {

    @Schema(description = "채택할 댓글")
    public record AnswerRequest(Long commentId) {
    }

    private final BoardAccess access;
    private final QnaAnswerService answers;

    public AppQnaController(BoardAccess access, QnaAnswerService answers) {
        this.access = access;
        this.answers = answers;
    }

    @PostMapping(value = "/articles/{id}/answer", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "질문답변: 답변 채택", description = "질문을 쓴 회원이 댓글 하나를 채택(웹의 채택 버튼과 같은 규칙, 거부는 409와 문구)")
    public void answer(@PathVariable String code, @PathVariable Long id, @RequestBody AnswerRequest request,
                       @AuthenticationPrincipal DatabaseUserPrincipal principal, Authentication authentication) {
        var board = access.openReadable(code, authentication);
        if (request.commentId() == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "채택할 댓글을 고르세요.");
        }
        answers.choose(board, id, request.commentId(), principal.getUserId());
    }
}
