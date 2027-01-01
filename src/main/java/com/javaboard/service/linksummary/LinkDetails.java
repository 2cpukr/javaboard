package com.javaboard.service.linksummary;

import com.javaboard.domain.board.Board;
import com.javaboard.domain.link.LinkDetail;
import com.javaboard.dto.board.LinkDetailView;
import com.javaboard.repository.link.LinkDetailRepository;
import com.javaboard.service.ai.AiChat;
import com.javaboard.service.common.SharedReads;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * "한국어로 자세히 보기" under the summary of a link to a page in another language (user decision 2026-12-30). Made when somebody
 * first opens it, so nobody pays for what nobody reads, and kept for every post with that link; those who open it at the
 * same moment wait for the same answer. Waits for the page and the AI: call it outside a transaction.
 */
@Service
public class LinkDetails {

    static final String UNREADABLE = "원문을 읽지 못했습니다. 위 주소를 눌러 보세요.";
    static final String LATER = "지금은 정리하지 못했습니다. 나중에 다시 눌러 주세요.";
    /** A page that could not be read is left alone this long. */
    private static final Duration AGAIN = Duration.ofHours(1);

    private final LinkSummaries links;
    private final LinkDetailRepository details;
    private final LinkSummarySettings settings;
    private final LinkSummaryBudget budget;
    private final LinkDetailPrompts prompts;
    private final PageReader pages;
    private final AiChat ai;
    private final TransactionTemplate transaction;
    private final SharedReads<String> making = new SharedReads<>(Duration.ofSeconds(100));

    LinkDetails(LinkSummaries links, LinkDetailRepository details, LinkSummarySettings settings, LinkSummaryBudget budget,
                LinkDetailPrompts prompts, PageReader pages, AiChat ai, TransactionTemplate transaction) {
        this.links = links;
        this.details = details;
        this.settings = settings;
        this.budget = budget;
        this.prompts = prompts;
        this.pages = pages;
        this.ai = ai;
        this.transaction = transaction;
    }

    /**
     * @param articleId a post of the board that the reader may read
     * @param address   a link in it as the post has it; one that shows no "자세히 보기" there is refused (404)
     */
    public LinkDetailView of(Board board, Long articleId, String address) {
        var page = links.detailed(board, articleId, address);
        var key = LinkSummaries.key(page);
        return making.get(key, () -> known(key), () -> make(key, page));
    }

    private Optional<LinkDetailView> known(String key) {
        return details.findByAddressKey(key)
                .filter(detail -> !detail.lines().isEmpty() || detail.getTriedAt().isAfter(Instant.now().minus(AGAIN)))
                .map(detail -> shown(detail.lines()));
    }

    private static LinkDetailView shown(List<String> lines) {
        return lines.isEmpty() ? LinkDetailView.none(UNREADABLE) : LinkDetailView.of(lines);
    }

    private LinkDetailView make(String key, URI address) {
        if (!ai.configured(settings.model()) || budget.usedUp()) {
            return LinkDetailView.none(LATER);
        }
        try {
            var lines = pages.read(address, settings::excludes).map(html -> PageText.of(html, PageText.MAX_DETAIL_TEXT))
                    .filter(PageText::readable).map(page -> WrittenDetail.of(ai.ask(settings.model(), prompts::rules, WrittenSummary.question(page),
                            WrittenDetail.MAX_ANSWER_TOKENS))).orElse(List.of());
            save(key, lines);
            return shown(lines);
        } catch (PageReader.NoAnswer | PageReader.Withheld e) {
            save(key, List.of());
            return LinkDetailView.none(UNREADABLE);
        } catch (AiChat.Unavailable | AiChat.Refused e) {
            // AiChat has told the administrators what they can mend.
            return LinkDetailView.none(LATER);
        }
    }

    private void save(String key, List<String> lines) {
        transaction.executeWithoutResult(status -> {
            var detail = details.findByAddressKey(key).orElseGet(() -> new LinkDetail(key));
            detail.tried(Instant.now(), lines);
            details.save(detail);
        });
    }
}
