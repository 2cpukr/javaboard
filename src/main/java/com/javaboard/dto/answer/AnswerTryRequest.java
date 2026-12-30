package com.javaboard.dto.answer;

public record AnswerTryRequest(Long boardId, String query) {

    public AnswerTryRequest {
        query = query == null ? "" : query.strip();
    }
}
