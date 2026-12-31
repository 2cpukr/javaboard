package com.javaboard.service.ai;

import com.javaboard.dto.ai.AiTryModel;
import com.javaboard.exception.BusinessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.math.MathContext;
import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

/**
 * An administrator trying prompts out: every model on the list whose AI has a key ({@link AiModels}) is asked the same at the same time, with the prompts as
 * they stand on the screen, saved or not. Nothing is kept but the count of the calls. One try at a time on the server.
 * Waits for the AIs: call it outside a transaction.
 */
@Component
public class AiTryOut {

    static final String WAIT = "앞의 시험이 끝난 뒤에 다시 누르세요.";
    static final String NO_KEY = "서버 .env에 AI의 키가 없어서 묻지 않았습니다. 키를 넣고 다시 시작하세요.";

    /**
     * What one model answered.
     *
     * @param now     whether it is the one asked now
     * @param seconds how long it took, e.g. {@code 1.2}; {@code null} when it was not asked
     * @param answer  its answer; {@code null} when there is none
     * @param failure why there is none, or none that can be used; {@code null} when there is
     * @param micros  about what it cost, in millionths of a dollar
     */
    public record Tried(AiModels.Model model, boolean now, String seconds, JsonNode answer, String failure, long micros) {

        /** For the screen. */
        public AiTryModel by() {
            return with(0);
        }

        /** The same when it was asked something more, for {@code more} millionths of a dollar. */
        public AiTryModel with(long more) {
            var thousand = BigDecimal.valueOf(micros + more).movePointLeft(3).round(new MathContext(2));
            return new AiTryModel(model.label() + (now ? " (지금 모델)" : ""), seconds == null ? null : seconds + "초"
                    + (thousand.signum() == 0 ? "" : ", 1,000번이면 약 " + thousand.stripTrailingZeros().toPlainString() + "달러"));
        }
    }

    private final AiChat ai;
    private final AtomicBoolean trying = new AtomicBoolean();

    public AiTryOut(AiChat ai) {
        this.ai = ai;
    }

    /**
     * @param use      what the feature asks now: that model comes first
     * @param typed    each AI's prompt by its id
     * @param question makes what they are asked; what it throws is thrown here
     */
    public List<Tried> ask(AiModelChoice use, AiPrompts prompts, Map<String, String> typed, Supplier<String> question, int maxTokens) {
        if (!trying.compareAndSet(false, true)) {
            throw new BusinessException(HttpStatus.TOO_MANY_REQUESTS, WAIT);
        }
        try (var asking = Executors.newVirtualThreadPerTaskExecutor()) {
            var asked = question.get();
            var ready = ai.ready();
            if (ready.isEmpty()) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, NO_KEY);
            }
            var now = ai.usedFirst(use);
            return ready.stream().sorted(Comparator.comparing(model -> !now.filter(model::equals).isPresent()))
                    .map(model -> CompletableFuture.supplyAsync(() -> ask(model, now.filter(model::equals).isPresent(), prompts,
                            typed.get(model.ai()), asked, maxTokens), asking))
                    .toList().stream().map(CompletableFuture::join).toList();
        } finally {
            trying.set(false);
        }
    }

    private Tried ask(AiModels.Model model, boolean now, AiPrompts prompts, String typed, String question, int maxTokens) {
        var prompt = AiPrompts.normalize(typed);
        if (prompt.isEmpty()) {
            return new Tried(model, now, null, null, AiPrompts.INVALID, 0);
        }
        long start = System.nanoTime();
        try {
            var answer = ai.askOne(model, prompts.rulesWith(prompt.get()), question, maxTokens);
            return new Tried(model, now, secondsSince(start), answer.json(), answer.json().isEmpty() ? answer.stopped() : null,
                    model.micros(answer.inputTokens(), answer.outputTokens()));
        } catch (AiChat.Refused | AiChat.Unavailable e) {
            return new Tried(model, now, secondsSince(start), null, why(e, model), 0);
        }
    }

    /** Why {@code model} did not answer, for an administrator. */
    static String why(RuntimeException refusal, AiModels.Model model) {
        if (!(refusal instanceof AiChat.Refused refused)) {
            return "답하지 않았습니다(" + refusal.getMessage() + "). 잠시 뒤에 다시 해 보세요.";
        }
        return refused.status() == 404 ? AiServices.nameOf(model.ai()) + "에 이 이름의 모델이 없습니다(404). 이름을 확인하세요."
                : "요청을 거부했습니다(" + refusal.getMessage() + "). 키와 모델 이름, 남은 금액을 확인하세요.";
    }

    private static String secondsSince(long start) {
        return String.format(Locale.ROOT, "%.1f", Duration.ofNanos(System.nanoTime() - start).toMillis() / 1000.0);
    }
}
