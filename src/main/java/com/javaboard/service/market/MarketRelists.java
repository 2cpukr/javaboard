package com.javaboard.service.market;

import com.javaboard.domain.board.ArticleHead;
import com.javaboard.domain.board.ExtraColumn;
import com.javaboard.repository.board.ArticleSummaryRepository;
import com.javaboard.service.member.ActiveGroups;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Whether a 중고장터 post may be put up again (다시 올리기): once, so its author does not fill the list from one old
 * post (again when the new post is gone), and no sooner than the board's interval after it was written. A board that
 * names a member group lets only its members, and them also while the post is on sale; elsewhere everyone may once it
 * is closed. The number of the new post is kept in the old one's {@link #RELISTED} column.
 */
@Component
public class MarketRelists {

    static final ExtraColumn RELISTED = ExtraColumn.TEXT_2;
    /** How far {@link #again} follows a post put up again over and over. */
    private static final int MOST_STEPS = 30;

    private final ArticleSummaryRepository summaries;
    private final DisplayTime displayTime;
    private final ActiveGroups groups;

    public MarketRelists(ArticleSummaryRepository summaries, DisplayTime displayTime, ActiveGroups groups) {
        this.groups = groups;
        this.summaries = summaries;
        this.displayTime = displayTime;
    }

    /** A board's settings: days from writing a post, and the id of the member group that alone may ({@code 0}: everyone). */
    record Rule(long days, long group) {

        /** Whether a post in this state may be put up again. */
        boolean takes(MarketStatus status) {
            return status.closed() || group != 0;
        }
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

    /** Whether the member may put their posts up again at all. */
    boolean allows(Rule rule, Long memberId) {
        return rule.group() == 0
                || memberId != null && groups.of(memberId).stream().anyMatch(group -> group.id() == rule.group());
    }

    /** The post this one was put up again as, the last one when that was put up again too; {@link Relist#NONE} for none. */
    Relist again(ArticleHead article) {
        Long last = null;
        var next = newPost(article);
        for (int step = 0; next != null && step < MOST_STEPS; step++) {
            var post = summaries.findById(next).orElse(null);
            if (post == null) {
                break;
            }
            last = next;
            next = newPost(post);
        }
        return last == null ? Relist.NONE : new Relist(false, last, null);
    }

    Relist of(ArticleHead article, Rule rule) {
        var again = again(article);
        if (again != Relist.NONE) {
            return again;
        }
        if (!rule.takes(MarketBoardSkin.status(article)) || !allows(rule, article.getAuthorId())) {
            return Relist.NONE;
        }
        var from = from(article, rule.days());
        return Instant.now().isBefore(from) ? new Relist(false, null, displayTime.formatMinutes(from))
                : new Relist(true, null, null);
    }

    /** Of these posts, the ones that may be put up again now. */
    Set<Long> open(Collection<? extends ArticleHead> posts, Rule rule) {
        var now = Instant.now();
        var may = posts.stream().filter(post -> rule.takes(MarketBoardSkin.status(post)) && !now.isBefore(from(post, rule.days()))
                        && allows(rule, post.getAuthorId()))
                .toList();
        var again = may.stream().map(MarketRelists::newPost).filter(id -> id != null).toList();
        var kept = new HashSet<>(again.isEmpty() ? List.<Long>of() : summaries.findExistingIds(again));
        var open = new HashSet<Long>();
        for (var post : may) {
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
