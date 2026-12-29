package com.javaboard.service.linksummary;

import com.javaboard.domain.link.LinkSummary;
import com.javaboard.repository.link.LinkSummaryRepository;
import com.javaboard.service.ai.AiChat;
import com.javaboard.service.outbox.OutboxHandler;
import com.javaboard.service.outbox.OutboxQueue;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

/**
 * Reads one queued link and has the AI summarise it, once for the whole site. The AI is sent the page's own words only:
 * no address, no member, nothing of the post. What the page says is a stranger's text and may try to give the AI orders,
 * so the AI has nothing to use but its answer, and that is cut short and shown as plain text. A site that did not answer
 * is tried again by itself at the times an administrator chose ({@link RetryTimes}); any page that cannot be read, when someone posts it again
 * after {@link #AGAIN} at the earliest. An AI that does not answer is asked again by the queue.
 */
@Component
class LinkSummaryWriter implements OutboxHandler {

    static final String KIND = "LINK_SUMMARY";
    static final Duration AGAIN = Duration.ofDays(1);

    private final LinkSummaryRepository summaries;
    private final LinkSummarySettings settings;
    private final PageReader pages;
    private final AiChat ai;
    private final LinkSummaryPrompts prompts;
    private final DisplayTime displayTime;
    private final TransactionTemplate transaction;
    private final OutboxQueue queue;

    LinkSummaryWriter(LinkSummaryRepository summaries, LinkSummarySettings settings, PageReader pages, AiChat ai,
                      LinkSummaryPrompts prompts, DisplayTime displayTime, TransactionTemplate transaction,
                      OutboxQueue queue) {
        this.summaries = summaries;
        this.settings = settings;
        this.pages = pages;
        this.ai = ai;
        this.prompts = prompts;
        this.displayTime = displayTime;
        this.transaction = transaction;
        this.queue = queue;
    }

    @Override
    public String kind() {
        return KIND;
    }

    @Override
    public int atOnce() {
        return 2;
    }

    @Override
    public String advice() {
        return "AI 서비스가 답하지 않습니다. 관리자 > AI 설정의 먼저 쓸 AI와 앱 로그를 확인하세요.";
    }

    /**
     * No transaction while the page and the AI are waited for. The payload is the address, after the number of times it
     * was put off and a space when it was.
     */
    @Override
    public void send(String payload) {
        int space = payload.indexOf(' ');
        int putOff = space < 0 ? 0 : Integer.parseInt(payload.substring(0, space));
        var address = URI.create(payload.substring(space + 1));
        var key = LinkSummaries.key(address);
        if (!settings.enabled() || !ai.configured() || settings.excludes(address.getHost()) || known(key, putOff > 0) || usedUp()) {
            return;
        }
        Optional<PageText> page;
        try {
            page = pages.read(address, settings::excludes).map(PageText::of).filter(PageText::readable);
        } catch (PageReader.NoAnswer e) {
            save(key, null, Optional.empty());
            settings.retryTimes().after(putOff).ifPresent(wait -> queue.addLater(KIND, (putOff + 1) + " " + address, wait));
            return;
        }
        if (page.isEmpty()) {
            save(key, null, Optional.empty());
            return;
        }
        try {
            var asked = Instant.now();
            save(key, asked, WrittenSummary.of(ai.ask(prompts::rules, WrittenSummary.question(page.get()),
                    WrittenSummary.MAX_ANSWER_TOKENS)));
        } catch (AiChat.Refused e) {
            // AiChat has told the administrators; the link is read again when someone posts it again.
            return;
        }
    }

    private boolean known(String key, boolean putOff) {
        return summaries.findByAddressKey(key)
                .filter(link -> link.written() || !putOff && link.getTriedAt().isAfter(Instant.now().minus(AGAIN))).isPresent();
    }

    private boolean usedUp() {
        return summaries.countByAskedAtGreaterThanEqual(displayTime.startOf(LocalDate.parse(displayTime.today())))
                >= settings.dailyLimit();
    }

    private void save(String key, Instant asked, Optional<WrittenSummary> written) {
        transaction.executeWithoutResult(status -> {
            var link = summaries.findByAddressKey(key).orElseGet(() -> new LinkSummary(key));
            link.tried(Instant.now(), asked, written.map(WrittenSummary::source).orElse(null),
                    written.map(WrittenSummary::title).orElse(null), written.map(WrittenSummary::summary).orElse(null));
            summaries.save(link);
        });
    }
}
