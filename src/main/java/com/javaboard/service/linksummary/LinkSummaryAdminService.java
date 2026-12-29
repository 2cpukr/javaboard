package com.javaboard.service.linksummary;

import com.javaboard.dto.linksummary.LinkSummaryAdminView;
import com.javaboard.dto.linksummary.LinkSummarySettingsRequest;
import com.javaboard.dto.linksummary.LinkSummaryTry;
import com.javaboard.dto.linksummary.LinkSummaryTryRequest;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.ai.AiChat;
import com.javaboard.service.settings.SettingChanges;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * The 링크 요약 screen (menu {@value #MENU}, super administrators only): the settings, each AI's prompt, and trying a link.
 * A try reads the page as a posted link's is read ({@link PageReader}), asks every AI that has a key at the same time and
 * keeps nothing but the count of the calls; sites left out and the day's limit do not matter to it. One try at a time.
 */
@Service
public class LinkSummaryAdminService {

    public static final String MENU = "link-summary";
    static final String INVALID_ADDRESS = "http:// 또는 https://로 시작하는 주소를 입력하세요.";
    static final String UNREADABLE = "페이지를 읽지 못했습니다(로그인이 필요하거나, 봇을 막거나, 글이 거의 없는 페이지).";
    static final String NO_ANSWER = "사이트가 답하지 않습니다. 잠시 뒤에 다시 해 보세요.";
    static final String WAIT = "앞의 시험이 끝난 뒤에 다시 누르세요.";

    private final LinkSummarySettings settings;
    private final LinkSummaryPrompts prompts;
    private final PageReader pages;
    private final AiChat ai;
    private final SettingChanges changes;
    private final AtomicBoolean trying = new AtomicBoolean();

    LinkSummaryAdminService(LinkSummarySettings settings, LinkSummaryPrompts prompts, PageReader pages, AiChat ai,
                            SettingChanges changes) {
        this.settings = settings;
        this.prompts = prompts;
        this.pages = pages;
        this.ai = ai;
        this.changes = changes;
    }

    @Transactional(readOnly = true)
    public LinkSummaryAdminView view() {
        return new LinkSummaryAdminView(settings.enabled(), settings.dailyLimit(), settings.excludedLines(),
                settings.retryTimes().toString(), ai.known().stream().map(known -> new LinkSummaryAdminView.Prompt(known.id(), known.name(), known.hasKey(),
                        prompts.saved(known.id()), prompts.first(known.id()))).toList());
    }

    @Transactional
    public void update(LinkSummarySettingsRequest request) {
        changes.saveIfChanged(LinkSummarySettings.ENABLED_KEY, String.valueOf(settings.enabled()), String.valueOf(request.enabled()));
        changes.saveIfChanged(LinkSummarySettings.LIMIT_KEY, String.valueOf(settings.dailyLimit()),
                request.dailyLimit() == null ? "" : request.dailyLimit().strip());
        changes.saveIfChanged(LinkSummarySettings.EXCLUDED_KEY, settings.excludedLines(),
                request.excluded() == null ? "" : request.excluded());
        changes.saveIfChanged(LinkSummarySettings.RETRY_KEY, settings.retryTimes().toString(),
                request.retryTimes() == null ? "" : request.retryTimes().strip());
    }

    @Transactional
    public void updatePrompt(String id, String prompt) {
        if (!prompts.has(id)) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "그런 AI가 없습니다.");
        }
        changes.saveIfChanged(LinkSummaryPrompts.key(id), prompts.saved(id), checked(prompt));
    }

    private static String checked(String prompt) {
        return LinkSummaryPrompts.normalize(prompt)
                .orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, "prompt", LinkSummaryPrompts.INVALID));
    }

    /** Waits for the page and the AIs, so not in a transaction. */
    public List<LinkSummaryTry> tryOut(LinkSummaryTryRequest request) {
        var address = PageReader.checked(request.address() == null ? null : request.address().strip())
                .orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, "address", INVALID_ADDRESS));
        if (!trying.compareAndSet(false, true)) {
            throw new BusinessException(HttpStatus.TOO_MANY_REQUESTS, WAIT);
        }
        try (var asking = Executors.newVirtualThreadPerTaskExecutor()) {
            var page = pages.read(address, host -> false).map(PageText::of).filter(PageText::readable)
                    .orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, "address", UNREADABLE));
            var question = WrittenSummary.question(page);
            return ai.known().stream().map(known -> CompletableFuture.supplyAsync(
                            () -> ask(known, request.prompts().get(known.id()), question), asking))
                    .toList().stream().map(CompletableFuture::join).toList();
        } catch (PageReader.NoAnswer e) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "address", NO_ANSWER);
        } finally {
            trying.set(false);
        }
    }

    private LinkSummaryTry ask(AiChat.Known known, String prompt, String question) {
        if (!known.hasKey()) {
            return failed(known, null, "서버 .env에 " + known.keyName() + "가 없어서 묻지 않았습니다.");
        }
        var written = LinkSummaryPrompts.normalize(prompt);
        if (written.isEmpty()) {
            return failed(known, null, LinkSummaryPrompts.INVALID);
        }
        long start = System.nanoTime();
        try {
            var answer = ai.askOne(known.id(), LinkSummaryPrompts.rulesWith(written.get()), question, WrittenSummary.MAX_ANSWER_TOKENS);
            var seconds = secondsSince(start);
            return WrittenSummary.of(answer.json())
                    .map(summary -> new LinkSummaryTry(known.id(), seconds, summary.source(), summary.title(), summary.summary(), null))
                    .orElseGet(() -> failed(known, seconds, "읽을 글이 없다고 하거나 정해진 형식으로 답하지 않았습니다."));
        } catch (AiChat.Refused e) {
            return failed(known, secondsSince(start), "요청을 거부했습니다(" + e.getMessage() + "). 키와 모델 이름, 남은 금액을 확인하세요.");
        } catch (AiChat.Unavailable e) {
            return failed(known, secondsSince(start), "답하지 않았습니다(" + e.getMessage() + "). 잠시 뒤에 다시 해 보세요.");
        }
    }

    private static LinkSummaryTry failed(AiChat.Known known, String seconds, String why) {
        return new LinkSummaryTry(known.id(), seconds, null, null, null, why);
    }

    private static String secondsSince(long start) {
        return String.format(Locale.ROOT, "%.1f", Duration.ofNanos(System.nanoTime() - start).toMillis() / 1000.0);
    }
}
