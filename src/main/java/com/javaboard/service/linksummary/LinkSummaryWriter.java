package com.javaboard.service.linksummary;

import com.javaboard.domain.link.LinkSummary;
import com.javaboard.repository.link.LinkSummaryRepository;
import com.javaboard.service.ai.AiChat;
import com.javaboard.service.outbox.OutboxHandler;
import com.javaboard.service.outbox.OutboxQueue;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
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
    private final LinkPages pages;
    private final AiChat ai;
    private final LinkSummaryPrompts prompts;
    private final LinkSummaryBudget budget;
    private final TransactionTemplate transaction;
    private final OutboxQueue queue;
    private final ApplicationEventPublisher events;

    LinkSummaryWriter(LinkSummaryRepository summaries, LinkSummarySettings settings, LinkPages pages, AiChat ai,
                      LinkSummaryPrompts prompts, LinkSummaryBudget budget, TransactionTemplate transaction,
                      OutboxQueue queue, ApplicationEventPublisher events) {
        this.summaries = summaries;
        this.settings = settings;
        this.pages = pages;
        this.ai = ai;
        this.prompts = prompts;
        this.budget = budget;
        this.transaction = transaction;
        this.queue = queue;
        this.events = events;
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
        return "AI 서비스가 답하지 않습니다. 관리자 > AI 설정의 쓸 모델과 앱 로그를 확인하세요.";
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
        if (!settings.enabled() || !ai.configured(settings.model()) || settings.excludes(address.getHost()) || known(key, putOff > 0)) {
            return;
        }
        Optional<LinkPage> page;
        try {
            if (pages.posts(address)) {
                save(key, null, false, pages.author(address, settings::excludes).map(WrittenSummary::author));
                return;
            }
            if (budget.usedUp()) {
                return;
            }
            page = pages.read(address, settings::excludes);
        } catch (PageReader.NoAnswer e) {
            save(key, null, false, Optional.empty());
            settings.retryTimes().after(putOff).ifPresent(wait -> queue.addLater(KIND, (putOff + 1) + " " + address, wait));
            return;
        } catch (PageReader.Withheld e) {
            page = Optional.empty();
        }
        if (page.isEmpty() || !page.get().text().readable()) {
            save(key, null, false, page.flatMap(LinkPage::unasked));
            return;
        }
        try {
            var asked = Instant.now();
            save(key, asked, page.get().more().isPresent(), WrittenSummary.of(ai.ask(settings.model(), prompts::rules, WrittenSummary.question(page.get().text()),
                    WrittenSummary.MAX_ANSWER_TOKENS), page.get().source()));
        } catch (AiChat.Refused e) {
            // AiChat has told the administrators; the link is read again when someone posts it again.
            return;
        }
    }

    private boolean known(String key, boolean putOff) {
        return summaries.findByAddressKey(key)
                .filter(link -> link.written() || !putOff && link.getTriedAt().isAfter(Instant.now().minus(AGAIN))).isPresent();
    }

    private void save(String key, Instant asked, boolean foreign, Optional<WrittenSummary> written) {
        transaction.executeWithoutResult(status -> {
            var link = summaries.findByAddressKey(key).orElseGet(() -> new LinkSummary(key));
            link.tried(Instant.now(), asked, foreign && written.map(WrittenSummary::summary).isPresent(), written.map(WrittenSummary::source).orElse(null),
                    written.map(WrittenSummary::title).orElse(null), written.map(WrittenSummary::summary).orElse(null));
            summaries.save(link);
            events.publishEvent(new ListedLinksChangedEvent());
        });
    }
}
