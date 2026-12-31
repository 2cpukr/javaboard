package com.javaboard.repository.board;

import com.javaboard.domain.board.ArticleSummary;
import com.javaboard.domain.report.BoardReport;
import com.javaboard.domain.report.ReportTarget;
import org.springframework.data.jpa.domain.Specification;

/**
 * Posts the AI closed as secret because it takes them for advertisements ({@code service.report.AiHeldPosts}), for the
 * lists of newest posts: they leave them out for everyone (user decision 2027-01-01), and have them back once somebody
 * opens the post. A secret post its author chose stays. A bare {@code not exists}: PostgreSQL then looks up the
 * reports of the posts it lists only (1.4 ms for the 1,000th of 400,000 posts with 20,000 reports); beside an {@code or}
 * it read every report (7 ms).
 */
public final class AiHeld {

    /** In a query of posts {@code a}: those the AI keeps closed. */
    static final String HELD = " exists (select 1 from BoardReport held where held.targetType = "
            + "com.javaboard.domain.report.ReportTarget.ARTICLE and held.targetId = a.id and held.holdsPost = true) ";
    /** In a query of posts {@code a}: all others. */
    static final String NOT_HELD = " not" + HELD;

    private AiHeld() {
    }

    /** {@link #NOT_HELD} for a query put together from conditions. */
    public static Specification<ArticleSummary> leftOut() {
        return (post, query, cb) -> {
            var reports = query.subquery(Integer.class);
            var held = reports.from(BoardReport.class);
            reports.select(cb.literal(1)).where(cb.equal(held.get("targetType"), ReportTarget.ARTICLE),
                    cb.equal(held.get("targetId"), post.get("id")), cb.isTrue(held.get("holdsPost")));
            return cb.not(cb.exists(reports));
        };
    }
}
