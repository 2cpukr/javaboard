package com.javaboard.service.answer;

import com.javaboard.service.ai.AiChat;
import com.javaboard.service.ai.AiEmbedding;
import com.javaboard.service.ai.SentText;
import com.javaboard.service.system.JobLabel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Keeps {@link PostVectors} in step with the posts of the boards that offer "AI 답 보기", once a minute: what is new or
 * changed is sent to {@link AiEmbedding}, the newest first and a part at a time, without personal data
 * ({@link SentText}) and never a secret one; what is gone, made secret or kept from AI is forgotten. A part is small enough for a computer without a graphics
 * card to answer in time, and what was made stays when a later part fails.
 * Nobody who writes waits for it, and no other feature needs to tell it anything.
 */
@Component
class PostVectorMaker {

    /** The start of a post says what it is about; 2,000 letters stay under the 8,192 tokens the service takes, in any script. */
    static final int MAX_TEXT = 2000;
    /** Posts read at once, and the most in one call. */
    static final int AT_ONCE = 50;
    /** The letters in one call: two of the longest posts with their titles, or many short ones. */
    static final int LETTERS = 4500;
    /** No call begins later than this after a run began. */
    private static final Duration RUN = Duration.ofMinutes(1);
    /** Looks through every post, so not each minute. */
    private static final Duration CLEANING = Duration.ofMinutes(30);
    private static final Logger log = LoggerFactory.getLogger(PostVectorMaker.class);

    private final PostVectors vectors;
    private final AnswerBoards boards;
    private final AiEmbedding embedding;
    private final Duration longest;
    private volatile String problem;
    private Instant cleaned = Instant.EPOCH;

    @Autowired
    PostVectorMaker(PostVectors vectors, AnswerBoards boards, AiEmbedding embedding) {
        this(vectors, boards, embedding, RUN);
    }

    PostVectorMaker(PostVectors vectors, AnswerBoards boards, AiEmbedding embedding, Duration longest) {
        this.longest = longest;
        this.vectors = vectors;
        this.boards = boards;
        this.embedding = embedding;
    }

    /** Why the last run stopped, for the admin screen; {@code null} when it did not. */
    String problem() {
        return problem;
    }

    @Scheduled(fixedDelayString = "${javaboard.ai.embedding.interval:1m}", initialDelayString = "${javaboard.ai.embedding.interval:1m}")
    @JobLabel("AI 답 보기의 글 벡터 만들기")
    void run() {
        try {
            if (!vectors.ready()) {
                return;
            }
            var chosen = boards.ids();
            vectors.forgetOthers(chosen);
            if (cleaned.isBefore(Instant.now().minus(CLEANING))) {
                vectors.forgetGone();
                cleaned = Instant.now();
            }
            if (!chosen.isEmpty() && embedding.configured()) {
                make();
            }
            problem = null;
        } catch (AiChat.Refused e) {
            problem = "AI가 요청을 거부했습니다(" + e.getMessage() + "). 키와 모델 이름, 남은 금액을 확인하세요.";
        } catch (AiChat.Unavailable e) {
            problem = "AI가 답하지 않았습니다(" + e.getMessage() + "). 1분 뒤에 다시 합니다.";
        } catch (DataAccessException e) {
            log.warn("Post vectors were not made: {}", e.toString());
            problem = "데이터베이스에 저장하지 못했습니다. 오류 기록을 확인하세요.";
        }
    }

    private void make() {
        var end = Instant.now().plus(longest);
        for (var board : boards.ids()) {
            // The boards are asked for again before each call: one may have been turned off meanwhile.
            while (Instant.now().isBefore(end) && boards.ids().contains(board)) {
                var posts = vectors.waiting(board, embedding.model(), MAX_TEXT + SentText.MARGIN, AT_ONCE);
                if (posts.isEmpty()) {
                    break;
                }
                var texts = together(posts);
                vectors.keep(board, embedding.model(), posts.subList(0, texts.size()), embedding.of(texts));
            }
        }
    }

    /** What is sent of the first of these posts: as many as fit in one call, one at least. */
    private static List<String> together(List<PostVectors.Waiting> posts) {
        var texts = new ArrayList<String>();
        int letters = 0;
        for (var post : posts) {
            var text = SentText.withoutPersonalData(post.title()) + "\n" + SentText.opening(post.text(), MAX_TEXT);
            letters += text.length();
            if (!texts.isEmpty() && letters > LETTERS) {
                break;
            }
            texts.add(text);
        }
        return texts;
    }
}
