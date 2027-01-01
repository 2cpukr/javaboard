package com.javaboard.service.linksummary;

import com.javaboard.dto.ai.AiTryModel;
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
import java.util.function.Supplier;

/**
 * The AI 링크 요약 screen (menu {@value #MENU}, super administrators only): the settings, each AI's prompts, and trying a link.
 * A try reads the page as a posted link's is read ({@link LinkPages}), asks every model whose AI has a key at the same time and
 * keeps nothing but the count of the calls; the day's limit does not matter to it, and a site left out is not asked about,
 * as in a post (user decision 2026-12-31). One try at a time.
 */
@Service
public class LinkSummaryAdminService {

    public static final String MENU = "link-summary";
    static final String INVALID_ADDRESS = "http:// 또는 https://로 시작하는 주소를 입력하세요.";
    static final String UNREADABLE = "페이지를 읽지 못했습니다(주소가 틀렸거나, 웹 페이지가 아니거나, 너무 큰 페이지). 글에는 링크만 나옵니다.";
    static final String BLOCKED = "사이트가 접속을 막았습니다(HTTP %d). 봇을 막거나 로그인이 필요한 사이트입니다. 글에는 링크만 나옵니다.";
    static final String HUNG_UP = "사이트가 접속을 끊었습니다(봇을 막는 사이트일 수 있습니다). 글에는 링크만 나옵니다.";
    static final String NOT_THERE = "없는 페이지입니다(HTTP %d). 글에는 링크만 나옵니다.";
    static final String NO_TEXT = "페이지는 열렸지만 본문이 거의 없고 제목도 알 수 없습니다(로그인이 필요하거나 봇인지 확인하는 페이지). 글에는 링크만 나옵니다.";
    static final String NO_ANSWER = "사이트가 답하지 않습니다. 잠시 뒤에 다시 해 보세요.";

    static final String LEFT_OUT = "요약하지 않을 사이트(%s)라서 묻지 않았습니다. 글에는 링크만 나옵니다.";

    /** Ends a try before an AI is asked: the link is to a site left out or leads to one, or there is too little to ask about. */
    private static class Unasked extends RuntimeException {
        private final transient LinkSummaryTry shown;

        Unasked(LinkSummaryTry shown) {
            super(null, null, false, false);
            this.shown = shown;
        }
    }

    static final String AUTHOR_ONLY = "이 사이트는 AI에 묻지 않고 누구 글인지만 보여 줍니다: %s";

    /** Stands where the summary would (user's words, 2027-01-01): nothing went wrong. */
    static final String SKIPPED = "프롬프트에 따라 요약하지 않았습니다.";

    /** Likewise, of a page with too little text. */
    static final String TITLE_ONLY = "본문이 거의 없어 AI에 묻지 않았습니다. 글에는 출처와 제목만 나옵니다.";

    private static final String NOT_AS_TOLD = "읽을 글이 없다고 하거나 정해진 형식으로 답하지 않았습니다.";

    private final LinkSummarySettings settings;
    private final TodayLinkSettings todayLinks;
    private final LinkSummaryPrompts prompts;
    private final LinkDetailPrompts detailPrompts;
    private final LinkPages pages;
    private final AiChat ai;
    private final AiTryOut tryOut;
    private final SettingChanges changes;

    LinkSummaryAdminService(LinkSummarySettings settings, TodayLinkSettings todayLinks, LinkSummaryPrompts prompts, LinkDetailPrompts detailPrompts,
                            LinkPages pages, AiChat ai, AiTryOut tryOut, SettingChanges changes) {
        this.settings = settings;
        this.todayLinks = todayLinks;
        this.prompts = prompts;
        this.detailPrompts = detailPrompts;
        this.pages = pages;
        this.ai = ai;
        this.tryOut = tryOut;
        this.changes = changes;
    }

    @Transactional(readOnly = true)
    public LinkSummaryAdminView view() {
        var today = todayLinks.chosen();
        return new LinkSummaryAdminView(settings.enabled(), settings.model().get(), settings.model().choices(), settings.detail(), settings.dailyLimit(), settings.excludedLines(),
                settings.retryTimes().toString(), today.get(0), today.get(1), prompts.views(ai, settings.model()), detailPrompts.views(ai, settings.model()));
    }

    @Transactional
    public void update(LinkSummarySettingsRequest request) {
        changes.saveIfChanged(LinkSummarySettings.ENABLED_KEY, String.valueOf(settings.enabled()), String.valueOf(request.enabled()));
        changes.saveIfChanged(LinkSummarySettings.MODEL_KEY, settings.model().get(), Objects.requireNonNullElse(request.model(), settings.model().get()));
        changes.saveIfChanged(LinkSummarySettings.DETAIL_KEY, String.valueOf(settings.detail()), String.valueOf(request.detail()));
        changes.saveIfChanged(LinkSummarySettings.LIMIT_KEY, String.valueOf(settings.dailyLimit()),
                request.dailyLimit() == null ? "" : request.dailyLimit().strip());
        changes.saveIfChanged(LinkSummarySettings.EXCLUDED_KEY, settings.excludedLines(),
                request.excluded() == null ? "" : request.excluded());
        changes.saveIfChanged(LinkSummarySettings.RETRY_KEY, settings.retryTimes().toString(),
                request.retryTimes() == null ? "" : request.retryTimes().strip());
        var today = todayLinks.chosen();
        saveFlag(TodayLinkSettings.PAGE_KEY, today.get(0), request.todayPage());
        saveFlag(TodayLinkSettings.SIDEBAR_KEY, today.get(1), request.todaySidebar());
    }

    private void saveFlag(String key, boolean now, Boolean asked) {
        changes.saveIfChanged(key, String.valueOf(now), String.valueOf(Objects.requireNonNullElse(asked, now)));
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
            return pages.posts(address) ? List.of(unasked(AUTHOR_ONLY.formatted(read(() -> pages.author(address, this::refused))))) : tryOut(address, request);
        } catch (Unasked e) {
            return List.of(e.shown);
        }
    }

    /** No AI was asked, and why. */
    private static LinkSummaryTry unasked(String why) {
        return new LinkSummaryTry(AiTryModel.none(), null, null, null, List.of(), why);
    }

    private List<LinkSummaryTry> tryOut(URI address, LinkSummaryTryRequest request) {
        var opened = new AtomicReference<LinkPage>();
        var summaries = tryOut.ask(settings.model(), prompts, request.prompts(), () -> {
            opened.set(read(() -> pages.read(address, this::refused)));
            if (!opened.get().text().readable()) {
                throw new Unasked(titleOnly(address, opened.get()));
            }
            return WrittenSummary.question(opened.get().text());
        }, WrittenSummary.MAX_ANSWER_TOKENS);
        var page = opened.get();
        var details = page.more().map(more -> tryOut.ask(settings.model(), detailPrompts, request.details(), () -> WrittenSummary.question(more),
                WrittenDetail.MAX_ANSWER_TOKENS)).orElse(List.of());
        return summaries.stream().map(summary -> shown(summary, page.source(), details.stream()
                .filter(detail -> detail.model().equals(summary.model())).findFirst().orElse(null))).toList();
    }

    /** As a post would show a page with too little text. */
    private static LinkSummaryTry titleOnly(URI address, LinkPage page) {
        return page.unasked().map(told -> new LinkSummaryTry(AiTryModel.none(), Objects.requireNonNullElseGet(told.source(), () -> PageSource.named(address.getHost())),
                told.title(), TITLE_ONLY, List.of(), null)).orElseGet(() -> unasked(NO_TEXT));
    }

    /** What is behind the link, when there is something to show. */
    private static <T> T read(Supplier<Optional<T>> page) {
        try {
            return page.get().orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, "address", UNREADABLE));
        } catch (PageReader.NoAnswer e) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "address", NO_ANSWER);
        } catch (PageReader.Withheld e) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "address", e.status() == 0 ? HUNG_UP
                    : (e.status() == 404 || e.status() == 410 ? NOT_THERE : BLOCKED).formatted(e.status()));
        }
    }

    private boolean refused(String host) {
        if (settings.excludes(host)) {
            throw new Unasked(unasked(LEFT_OUT.formatted(host)));
        }
        return false;
    }

    /**
     * @param source what the page says it is from
     * @param detail what the AI said to "자세히 보기"; {@code null} when it was not asked
     */
    private static LinkSummaryTry shown(AiTryOut.Tried tried, String source, AiTryOut.Tried detail) {
        var summary = tried.failure() == null ? WrittenSummary.of(tried.answer(), source) : Optional.<WrittenSummary>empty();
        if (summary.isPresent() && summary.get().summary() == null) {
            return new LinkSummaryTry(tried.with(0), summary.get().source(), summary.get().title(), SKIPPED, List.of(), null);
        }
        var lines = detail == null || detail.failure() != null ? List.<String>of() : WrittenDetail.of(detail.answer());
        var failure = tried.failure() != null ? tried.failure() : summary.isEmpty() ? NOT_AS_TOLD
                : detail != null && lines.isEmpty() ? "자세히 보기: " + Objects.requireNonNullElse(detail.failure(), NOT_AS_TOLD) : null;
        return new LinkSummaryTry(tried.with(detail == null ? 0 : detail.micros()), summary.map(WrittenSummary::source).orElse(null),
                summary.map(WrittenSummary::title).orElse(null), summary.map(WrittenSummary::summary).orElse(null), lines, failure);
    }
}
