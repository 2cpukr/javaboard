package com.javaboard.service.admin.dashboard;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.repository.analytics.VisitLogRepository;
import com.javaboard.repository.board.ArticleCommentRepository;
import com.javaboard.repository.board.ArticleRepository;
import com.javaboard.repository.member.UserProfileRepository;
import com.javaboard.service.common.KeptValue;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;

/**
 * The admin dashboard's site summary ("사이트 요약"): active members and those that joined in the last 24 hours, posts
 * and comments written in the last 24 hours, and members that visited in the last 7 days (today and the 6 days before,
 * in the storage time zone, from {@code visit_logs}). Counted at most every {@link #REFRESH} per server, so opening the
 * dashboard often costs nothing; the counts use indexes ({@code V74}).
 */
@Service
public class SiteActivity {

    static final Duration REFRESH = Duration.ofMinutes(5);
    static final Duration RECENT = Duration.ofHours(24);
    static final int ACTIVE_DAYS = 7;

    /** The counts, and when they were counted. */
    public record Summary(long members, long newMembers, long articles, long comments, long activeMembers,
                          Instant countedAt) {
    }

    private final UserProfileRepository profiles;
    private final ArticleRepository articles;
    private final ArticleCommentRepository comments;
    private final VisitLogRepository visits;
    private final StorageTimeZone storageTimeZone;

    private final KeptValue<Summary> kept = new KeptValue<>(REFRESH);

    public SiteActivity(UserProfileRepository profiles, ArticleRepository articles, ArticleCommentRepository comments,
                        VisitLogRepository visits, StorageTimeZone storageTimeZone) {
        this.profiles = profiles;
        this.articles = articles;
        this.comments = comments;
        this.visits = visits;
        this.storageTimeZone = storageTimeZone;
    }

    /** The counts, at most {@link #REFRESH} old. */
    @Transactional(readOnly = true)
    public Summary now() {
        var now = Instant.now();
        return kept.get(now, () -> count(now));
    }

    /** Forgets the counts, so the next {@link #now()} counts again (tests). */
    public void forget() {
        kept.clear();
    }

    private Summary count(Instant now) {
        var since = now.minus(RECENT);
        LocalDate from = LocalDate.now(storageTimeZone.zone()).minusDays(ACTIVE_DAYS - 1);
        return new Summary(profiles.countActiveMembers(), profiles.countActiveMembersJoinedSince(since),
                articles.countWrittenSince(since), comments.countWrittenSince(since), visits.countMembersSince(from), now);
    }
}
