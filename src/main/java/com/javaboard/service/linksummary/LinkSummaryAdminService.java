package com.javaboard.service.linksummary;

import com.javaboard.dto.linksummary.LinkSummaryAdminView;
import com.javaboard.dto.linksummary.LinkSummarySettingsRequest;
import com.javaboard.dto.linksummary.LinkSummaryTry;
import com.javaboard.dto.linksummary.LinkSummaryTryRequest;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.ai.AiChat;
import com.javaboard.service.ai.AiTryOut;
import com.javaboard.service.settings.SettingChanges;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.util.List;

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

    private final LinkSummarySettings settings;
    private final LinkSummaryPrompts prompts;
    private final PageReader pages;
    private final AiChat ai;
    private final AiTryOut tryOut;
    private final SettingChanges changes;

    LinkSummaryAdminService(LinkSummarySettings settings, LinkSummaryPrompts prompts, PageReader pages, AiChat ai,
                            AiTryOut tryOut, SettingChanges changes) {
        this.settings = settings;
        this.prompts = prompts;
        this.pages = pages;
        this.ai = ai;
        this.tryOut = tryOut;
        this.changes = changes;
    }

    @Transactional(readOnly = true)
    public LinkSummaryAdminView view() {
        return new LinkSummaryAdminView(settings.enabled(), settings.dailyLimit(), settings.excludedLines(),
                settings.retryTimes().toString(), prompts.views(ai));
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
        prompts.update(changes, id, prompt);
    }

    /** Waits for the page and the AIs, so not in a transaction. */
    public List<LinkSummaryTry> tryOut(LinkSummaryTryRequest request) {
        var address = PageReader.checked(request.address() == null ? null : request.address().strip())
                .orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, "address", INVALID_ADDRESS));
        return tryOut.ask(prompts, request.prompts(), () -> question(address), WrittenSummary.MAX_ANSWER_TOKENS).stream()
                .map(LinkSummaryAdminService::shown).toList();
    }

    private String question(URI address) {
        try {
            return pages.read(address, host -> false).map(PageText::of).filter(PageText::readable).map(WrittenSummary::question)
                    .orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, "address", UNREADABLE));
        } catch (PageReader.NoAnswer e) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "address", NO_ANSWER);
        }
    }

    private static LinkSummaryTry shown(AiTryOut.Tried tried) {
        if (tried.failure() != null) {
            return new LinkSummaryTry(tried.ai(), tried.seconds(), null, null, null, tried.failure());
        }
        return WrittenSummary.of(tried.answer()).map(summary -> new LinkSummaryTry(tried.ai(), tried.seconds(), summary.source(),
                summary.title(), summary.summary(), null)).orElseGet(() -> new LinkSummaryTry(tried.ai(), tried.seconds(), null,
                null, null, "읽을 글이 없다고 하거나 정해진 형식으로 답하지 않았습니다."));
    }
}
