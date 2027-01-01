package com.javaboard.service.adcheck;

import com.javaboard.repository.board.ArticleCommentRepository;
import com.javaboard.repository.board.ArticleSummaryRepository;
import com.javaboard.service.member.MemberRecords;
import com.javaboard.service.report.AiReports;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;

/**
 * Members who joined long ago and wrote a lot ({@link AdCheckSettings#skipDays}, {@link AdCheckSettings#skipPosts}, both
 * needed): what they write is not looked at (user decision 2027-01-01). One the AI caught before is, unless that
 * turned out to be no advertisement. Only posts and comments anybody may read count, and no more are read than needed.
 */
@Component
class LongStandingMembers {

    private final AdCheckSettings settings;
    private final MemberRecords members;
    private final AiReports reports;
    private final ArticleSummaryRepository articles;
    private final ArticleCommentRepository comments;

    LongStandingMembers(AdCheckSettings settings, MemberRecords members, AiReports reports, ArticleSummaryRepository articles,
                        ArticleCommentRepository comments) {
        this.settings = settings;
        this.members = members;
        this.reports = reports;
        this.articles = articles;
        this.comments = comments;
    }

    /** @param memberId {@code null}: a visitor */
    boolean include(Long memberId) {
        int days = settings.skipDays();
        int posts = settings.skipPosts();
        if (memberId == null || days == 0 || posts == 0) {
            return false;
        }
        var joinedBy = Instant.now().minus(Duration.ofDays(days));
        return members.joinedAt(memberId).filter(joined -> !joined.isAfter(joinedBy)).isPresent()
                && wrote(memberId, posts) && !reports.caught(memberId);
    }

    private boolean wrote(Long memberId, int least) {
        int missing = least - articles.findOpenIdsByAuthor(memberId, Limit.of(least)).size();
        return missing <= 0 || comments.findOpenIdsByAuthor(memberId, Limit.of(missing)).size() >= missing;
    }
}
