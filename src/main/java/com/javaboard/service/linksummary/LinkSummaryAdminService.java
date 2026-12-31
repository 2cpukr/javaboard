package com.javaboard.service.linksummary;

import com.javaboard.dto.linksummary.LinkSummaryAdminView;
import com.javaboard.dto.linksummary.LinkSummaryPromptRequest;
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
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

/**
 * The AI 링크 요약 screen (menu {@value #MENU}, super administrators only): the settings, each AI's prompts, and trying a link.
 * A try reads the page as a posted link's is read ({@link PageReader}), asks every AI that has a key at the same time and
 * keeps nothing but the count of the calls; the day's limit does not matter to it, and a site left out is not asked about,
 * as in a post (user decision 2026-12-31). One try at a time.
 */
@Service
public class LinkSummaryAdminService {

    public static final String MENU = "link-summary";
    static final String INVALID_ADDRESS = "http:// 또는 https://로 시작하는 주소를 입력하세요.";
    static final String UNREADABLE = "페이지를 읽지 못했습니다(로그인이 필요하거나, 봇을 막거나, 글이 거의 없는 페이지).";
    static final String NO_ANSWER = "사이트가 답하지 않습니다. 잠시 뒤에 다시 해 보세요.";

    static final String LEFT_OUT = "요약하지 않을 사이트(%s)라서 묻지 않았습니다. 글에는 링크만 나옵니다.";

    /** The link is to a site left out, or leads to one. */
    private static class LeftOut extends RuntimeException {
        LeftOut(String host) {
            super(LEFT_OUT.formatted(host), null, false, false);
        }
    }

    private static final String NOT_AS_TOLD = "읽을 글이 없다고 하거나 정해진 형식으로 답하지 않았습니다.";

    private final LinkSummarySettings settings;
    private final LinkSummaryPrompts prompts;
    private final LinkDetailPrompts detailPrompts;
    private final PageReader pages;
    private final AiChat ai;
    private final AiTryOut tryOut;
    private final SettingChanges changes;

    LinkSummaryAdminService(LinkSummarySettings settings, LinkSummaryPrompts prompts, LinkDetailPrompts detailPrompts,
                            PageReader pages, AiChat ai, AiTryOut tryOut, SettingChanges changes) {
        this.settings = settings;
        this.prompts = prompts;
        this.detailPrompts = detailPrompts;
        this.pages = pages;
        this.ai = ai;
        this.tryOut = tryOut;
        this.changes = changes;
    }

    @Transactional(readOnly = true)
    public LinkSummaryAdminView view() {
        return new LinkSummaryAdminView(settings.enabled(), settings.detail(), settings.dailyLimit(), settings.excludedLines(),
                settings.retryTimes().toString(), prompts.views(ai), detailPrompts.views(ai));
    }

    @Transactional
    public void update(LinkSummarySettingsRequest request) {
        changes.saveIfChanged(LinkSummarySettings.ENABLED_KEY, String.valueOf(settings.enabled()), String.valueOf(request.enabled()));
        changes.saveIfChanged(LinkSummarySettings.DETAIL_KEY, String.valueOf(settings.detail()), String.valueOf(request.detail()));
        changes.saveIfChanged(LinkSummarySettings.LIMIT_KEY, String.valueOf(settings.dailyLimit()),
                request.dailyLimit() == null ? "" : request.dailyLimit().strip());
        changes.saveIfChanged(LinkSummarySettings.EXCLUDED_KEY, settings.excludedLines(),
                request.excluded() == null ? "" : request.excluded());
        changes.saveIfChanged(LinkSummarySettings.RETRY_KEY, settings.retryTimes().toString(),
                request.retryTimes() == null ? "" : request.retryTimes().strip());
    }

    @Transactional
    public void updatePrompt(String id, LinkSummaryPromptRequest request) {
        prompts.update(changes, id, request.prompt());
        detailPrompts.update(changes, "detail", id, request.detail());
    }

    /**
     * Waits for the page and the AIs, so not in a transaction. What "한국어로 자세히 보기" would open is asked after the summary, of
     * a page in another language only.
     */
    public List<LinkSummaryTry> tryOut(LinkSummaryTryRequest request) {
        var address = PageReader.checked(request.address() == null ? null : request.address().strip())
                .orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, "address", INVALID_ADDRESS));
        try {
            return tryOut(address, request);
        } catch (LeftOut e) {
            return ai.known().stream().map(known -> new LinkSummaryTry(known.id(), null, null, null, null, List.of(), e.getMessage())).toList();
        }
    }

    private List<LinkSummaryTry> tryOut(URI address, LinkSummaryTryRequest request) {
        var html = new AtomicReference<String>();
        var summaries = tryOut.ask(prompts, request.prompts(), () -> {
            html.set(read(address));
            return WrittenSummary.question(PageText.of(html.get()));
        }, WrittenSummary.MAX_ANSWER_TOKENS);
        var page = PageText.of(html.get(), PageText.MAX_DETAIL_TEXT);
        var details = page.foreign() ? tryOut.ask(detailPrompts, request.details(), () -> WrittenSummary.question(page),
                WrittenDetail.MAX_ANSWER_TOKENS) : List.<AiTryOut.Tried>of();
        var source = PageSource.of(address.getHost(), html.get());
        return summaries.stream().map(summary -> shown(summary, source, details.stream()
                .filter(detail -> detail.ai().equals(summary.ai())).findFirst().orElse(null))).toList();
    }

    /** The page, when there is something in it to summarise. */
    private String read(URI address) {
        try {
            return pages.read(address, this::refused).filter(html -> PageText.of(html).readable())
                    .orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, "address", UNREADABLE));
        } catch (PageReader.NoAnswer e) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "address", NO_ANSWER);
        }
    }

    private boolean refused(String host) {
        if (settings.excludes(host)) {
            throw new LeftOut(host);
        }
        return false;
    }

    /**
     * @param source what the page says it is from
     * @param detail what the AI said to "자세히 보기"; {@code null} when it was not asked
     */
    private static LinkSummaryTry shown(AiTryOut.Tried tried, String source, AiTryOut.Tried detail) {
        var summary = tried.failure() == null ? WrittenSummary.of(tried.answer(), source) : Optional.<WrittenSummary>empty();
        var lines = detail == null || detail.failure() != null ? List.<String>of() : WrittenDetail.of(detail.answer());
        var failure = tried.failure() != null ? tried.failure() : summary.isEmpty() ? NOT_AS_TOLD
                : detail != null && lines.isEmpty() ? "자세히 보기: " + Objects.requireNonNullElse(detail.failure(), NOT_AS_TOLD) : null;
        return new LinkSummaryTry(tried.ai(), tried.seconds(), summary.map(WrittenSummary::source).orElse(null),
                summary.map(WrittenSummary::title).orElse(null), summary.map(WrittenSummary::summary).orElse(null), lines, failure);
    }
}
