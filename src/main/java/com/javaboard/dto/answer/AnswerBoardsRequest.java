package com.javaboard.dto.answer;

import com.javaboard.domain.answer.ListAnswers;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.Map;

public record AnswerBoardsRequest(@Schema(description = "게시판 번호마다 \"AI 답 보기\"를 볼 사람: OFF, ADMINS(관리자만), MEMBERS(모든 회원). 없는 게시판은 그대로 둠.")
                                  Map<Long, ListAnswers> boards) {

    public AnswerBoardsRequest {
        boards = boards == null ? Map.of() : boards;
    }
}
