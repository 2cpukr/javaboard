package com.javaboard.service.answer;

import com.javaboard.service.ai.AiChat;
import com.javaboard.service.ai.AiEmbedding;
import com.javaboard.service.aiuse.AiBoardUse;
import org.springframework.stereotype.Component;

import java.util.Set;

/** The boards of "AI 답 보기", tried by administrators only or not (their posts are sent all the same), for under the privacy policy. */
@Component
class AnsweredBoards implements AiBoardUse {

    private final AnswerBoards boards;
    private final AiChat ai;
    private final AnswerSettings settings;
    private final AiEmbedding embedding;
    private final PostVectors vectors;

    AnsweredBoards(AnswerBoards boards, AiChat ai, AnswerSettings settings, AiEmbedding embedding, PostVectors vectors) {
        this.boards = boards;
        this.ai = ai;
        this.settings = settings;
        this.embedding = embedding;
        this.vectors = vectors;
    }

    @Override
    public int order() {
        return 20;
    }

    @Override
    public String name() {
        return "AI 답 보기";
    }

    @Override
    public Set<Long> boardIds() {
        return ai.configured(settings.model()) || embedding.configured() && vectors.ready() ? boards.ids() : Set.of();
    }
}
