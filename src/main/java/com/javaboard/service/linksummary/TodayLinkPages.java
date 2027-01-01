package com.javaboard.service.linksummary;

import com.javaboard.domain.link.LinkSummary;
import com.javaboard.dto.linksummary.TodayLinksView.Item;
import com.javaboard.repository.board.ArticleSummaryRepository;
import com.javaboard.repository.link.ListedLinks;
import com.javaboard.repository.link.ListedLinks.Listed;
import com.javaboard.repository.link.ListedLinks.Wanted;
import com.javaboard.service.board.ArticleQueryService;
import com.javaboard.service.board.ArticleQueryService.RecentArticle;
import com.javaboard.service.common.RecentCache;
import com.javaboard.service.common.SharedReads;
import com.javaboard.service.settings.HostList;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * What {@link TodayLinks} shows, read once and kept for {@code javaboard.today-links.kept} (a minute): the boxes stand on
 * nearly every page. A link or post that is new, changed, made secret or gone on this server is seen at once
 * ({@link ListedLinksChangedEvent}); the numbers of comments and opens may be that minute late. Nothing of a viewer is kept.
 */
@Component
class TodayLinkPages {

    private static final int MAX_KEPT = 500;
    private static final Duration WAIT = Duration.ofSeconds(5);

    /** @param change how many changes there were: what was read before one is not found after it */
    private record Key(long change, LocalDate today, String what, Wanted wanted, int from, int count) {
    }

    private final ListedLinks links;
    private final ArticleSummaryRepository summaries;
    private final ArticleQueryService articles;
    private final LinkDays days;
    private final TransactionTemplate transaction;
    private final AtomicLong changes = new AtomicLong();
    private final RecentCache<Key, Object> kept;
    private final SharedReads<Key> reads = new SharedReads<>(WAIT);

    TodayLinkPages(ListedLinks links, ArticleSummaryRepository summaries, ArticleQueryService articles, LinkDays days,
                   TransactionTemplate transaction, @Value("${javaboard.today-links.kept:1m}") Duration time) {
        this.links = links;
        this.summaries = summaries;
        this.articles = articles;
        this.days = days;
        this.transaction = transaction;
        this.kept = new RecentCache<>(MAX_KEPT, time);
    }

    List<Item> items(Wanted wanted, int from, int count) {
        return kept("items", wanted, from, count, () -> read(wanted, from, count));
    }

    int count(Wanted wanted, int most) {
        return kept("count", wanted, 0, most, () -> links.count(wanted, most));
    }

    Optional<Instant> last(Wanted wanted) {
        return kept("last", wanted, 0, 0, () -> links.last(wanted));
    }

    Optional<Instant> first(Wanted wanted) {
        return kept("first", wanted, 0, 0, () -> links.first(wanted));
    }

    List<Instant> times(Wanted wanted, int most) {
        return kept("times", wanted, 0, most, () -> links.times(wanted, most));
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onChange(ListedLinksChangedEvent event) {
        changes.incrementAndGet();
    }

    @SuppressWarnings("unchecked")
    private <T> T kept(String what, Wanted wanted, int from, int count, Supplier<T> load) {
        var key = new Key(changes.get(), days.today(), what, wanted, from, count);
        return reads.get(key, () -> kept.get(key).map(value -> (T) value), () -> {
            var read = transaction.execute(status -> load.get());
            kept.put(key, read);
            return read;
        });
    }

    private List<Item> read(Wanted wanted, int from, int count) {
        var found = links.find(wanted, from, count);
        if (found.isEmpty()) {
            return List.of();
        }
        var boards = found.stream().map(listed -> listed.link().getBoardId()).distinct().toList();
        // One made secret or deleted has no links here; should one be left, it does not show.
        var open = summaries.findOnBoards(boards, found.stream().map(listed -> listed.link().getArticleId()).distinct().toList())
                .stream().filter(post -> !post.isSecret()).toList();
        var posts = articles.withBoards(open).stream().collect(Collectors.toMap(post -> post.article().id(), Function.identity()));
        return found.stream().filter(listed -> posts.containsKey(listed.link().getArticleId()))
                .map(listed -> item(listed, wanted, posts.get(listed.link().getArticleId()))).toList();
    }

    private Item item(Listed listed, Wanted wanted, RecentArticle post) {
        var link = listed.link();
        var written = Optional.ofNullable(listed.summary());
        // Of a post on X, only whose it is may be told, also where a summary is left from before that decision.
        var told = written.filter(summary -> !HostList.covers(wanted.untold(), link.getHost()));
        return new Item(written.map(LinkSummary::getId).orElse(null), link.getAddress(),
                written.map(LinkSummary::getSource).orElseGet(() -> PageSource.named(link.getHost())),
                told.map(LinkSummary::getTitle).orElse(null), told.map(LinkSummary::getSummary).orElse(null),
                written.map(LinkSummary::getOpens).orElse(0L), days.of(link.getListedAt()), days.written(link.getListedAt()), post);
    }
}
