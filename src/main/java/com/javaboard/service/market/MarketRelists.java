package com.javaboard.service.market;

import com.javaboard.domain.board.ArticleHead;
import com.javaboard.domain.board.ExtraColumn;
import com.javaboard.repository.board.ArticleSummaryRepository;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Whether a closed 중고장터 post may be put up again (다시 올리기): once, so its author does not fill the list from one old
 * post (again when the new post is gone), and no sooner than the board's interval after it was written. The number of
 * the new post is kept in the old one's {@link #RELISTED} column.
 */
@Component
public class MarketRelists {

    static final ExtraColumn RELISTED = ExtraColumn.TEXT_2;

    private final ArticleSummaryRepository summaries;
    private final DisplayTime displayTime;

    public MarketRelists(ArticleSummaryRepository summaries, DisplayTime displayTime) {
        this.summaries = summaries;
        this.displayTime = displayTime;
    }

    /**
     * What a post's author may do with it.
     *
     * @param now    it may be put up again now
     * @param postId the post it was put up again as, {@code null} for none
     * @param from   when it may be put up again, {@code null} when the interval is over
     */
    public record Relist(boolean now, Long postId, String from) {

        static final Relist NONE = new Relist(false, null, null);

        /** Why it cannot be put up again now. */
        String refusal() {
            return postId != null ? "이미 다시 올린 글입니다."
                    : from != null ? from + "부터 다시 올릴 수 있습니다." : "거래가 끝난 글만 다시 올릴 수 있습니다.";
        }
    }

    Relist of(ArticleHead article, long days) {
        if (!MarketBoardSkin.status(article).closed()) {
            return Relist.NONE;
        }
        var again = newPost(article);
        if (again != null && summaries.existsById(again)) {
            return new Relist(false, again, null);
        }
        var from = from(article, days);
        return Instant.now().isBefore(from) ? new Relist(false, null, displayTime.formatMinutes(from))
                : new Relist(true, null, null);
    }

    /** Of these posts, the ones that may be put up again now. */
    Set<Long> open(Collection<? extends ArticleHead> posts, long days) {
        var now = Instant.now();
        var closed = posts.stream().filter(post -> MarketBoardSkin.status(post).closed() && !now.isBefore(from(post, days)))
                .toList();
        var again = closed.stream().map(MarketRelists::newPost).filter(id -> id != null).toList();
        var kept = new HashSet<>(again.isEmpty() ? List.<Long>of() : summaries.findExistingIds(again));
        var open = new HashSet<Long>();
        for (var post : closed) {
            if (!kept.contains(newPost(post))) {
                open.add(post.getId());
            }
        }
        return open;
    }

    private static Instant from(ArticleHead article, long days) {
        return article.getCreatedAt().plus(Duration.ofDays(days));
    }

    private static Long newPost(ArticleHead article) {
        return article.getExtras().get(RELISTED) instanceof String id && id.matches("\\d{1,18}") ? Long.valueOf(id) : null;
    }
}
