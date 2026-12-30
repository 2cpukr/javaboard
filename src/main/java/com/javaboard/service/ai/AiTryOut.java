package com.javaboard.service.ai;

import com.javaboard.exception.BusinessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

/**
 * An administrator trying prompts out: every AI that has a key is asked the same at the same time, with the prompts as
 * they stand on the screen, saved or not. Nothing is kept but the count of the calls. One try at a time on the server.
 * Waits for the AIs: call it outside a transaction.
 */
@Component
public class AiTryOut {

    static final String WAIT = "앞의 시험이 끝난 뒤에 다시 누르세요.";

    /**
     * What one AI answered.
     *
     * @param seconds how long it took, e.g. {@code 1.2}; {@code null} when it was not asked
     * @param answer  its answer; {@code null} when there is none
     * @param failure why there is none; {@code null} when there is
     */
    public record Tried(String ai, String seconds, JsonNode answer, String failure) {
    }

    private final AiChat ai;
    private final AtomicBoolean trying = new AtomicBoolean();

    public AiTryOut(AiChat ai) {
        this.ai = ai;
    }

    /**
     * @param typed    each AI's prompt by its id
     * @param question makes what they are asked; what it throws is thrown here
     */
    public List<Tried> ask(AiPrompts prompts, Map<String, String> typed, Supplier<String> question, int maxTokens) {
        if (!trying.compareAndSet(false, true)) {
            throw new BusinessException(HttpStatus.TOO_MANY_REQUESTS, WAIT);
        }
        try (var asking = Executors.newVirtualThreadPerTaskExecutor()) {
            var asked = question.get();
            return ai.known().stream().map(known -> CompletableFuture.supplyAsync(
                            () -> ask(known, prompts, typed.get(known.id()), asked, maxTokens), asking))
                    .toList().stream().map(CompletableFuture::join).toList();
        } finally {
            trying.set(false);
        }
    }

    private Tried ask(AiChat.Known known, AiPrompts prompts, String typed, String question, int maxTokens) {
        if (!known.hasKey()) {
            return new Tried(known.id(), null, null, "서버 .env에 " + known.keyName() + "가 없어서 묻지 않았습니다.");
        }
        var prompt = AiPrompts.normalize(typed);
        if (prompt.isEmpty()) {
            return new Tried(known.id(), null, null, AiPrompts.INVALID);
        }
        long start = System.nanoTime();
        try {
            var answer = ai.askOne(known.id(), prompts.rulesWith(prompt.get()), question, maxTokens);
            return new Tried(known.id(), secondsSince(start), answer.json(), null);
        } catch (AiChat.Refused e) {
            return new Tried(known.id(), secondsSince(start), null,
                    "요청을 거부했습니다(" + e.getMessage() + "). 키와 모델 이름, 남은 금액을 확인하세요.");
        } catch (AiChat.Unavailable e) {
            return new Tried(known.id(), secondsSince(start), null, "답하지 않았습니다(" + e.getMessage() + "). 잠시 뒤에 다시 해 보세요.");
        }
    }

    private static String secondsSince(long start) {
        return String.format(Locale.ROOT, "%.1f", Duration.ofNanos(System.nanoTime() - start).toMillis() / 1000.0);
    }
}
