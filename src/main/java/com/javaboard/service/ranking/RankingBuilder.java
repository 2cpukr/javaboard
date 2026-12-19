package com.javaboard.service.ranking;

import com.javaboard.domain.ranking.MemberRanking;
import com.javaboard.domain.ranking.MemberRankingPeriod;
import com.javaboard.domain.ranking.RankingCategory;
import com.javaboard.domain.ranking.RankingPeriod;
import com.javaboard.repository.ranking.MemberRankingPeriodRepository;
import com.javaboard.repository.ranking.MemberRankingRepository;
import com.javaboard.service.settings.ServiceTimeZone;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import com.javaboard.service.system.JobLabel;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Counts the member rankings once a week or month has ended (in the site's time zone; weeks from Monday) and keeps
 * them, so pages only read what was saved. Checked every hour ({@code javaboard.ranking.cron}); a period already
 * counted is skipped, and when two servers count the same one the second gives way (unique period). Only the last
 * period of each kind is kept: older ones are deleted, places included. Ties share a place (1, 2, 2, 4).
 */
@Component
public class RankingBuilder {

    private static final Logger log = LoggerFactory.getLogger(RankingBuilder.class);

    private final RankingScores scores;
    private final MemberRankingPeriodRepository periods;
    private final MemberRankingRepository rankings;
    private final ServiceTimeZone timeZone;
    private final TransactionTemplate transactions;

    public RankingBuilder(RankingScores scores, MemberRankingPeriodRepository periods, MemberRankingRepository rankings,
                          ServiceTimeZone timeZone, TransactionTemplate transactions) {
        this.scores = scores;
        this.periods = periods;
        this.rankings = rankings;
        this.timeZone = timeZone;
        this.transactions = transactions;
    }

    @Scheduled(cron = "${javaboard.ranking.cron:0 10 * * * *}")
    @JobLabel("회원 순위 집계")
    public void countFinished() {
        var today = LocalDate.now(timeZone.zone());
        for (var period : RankingPeriod.values()) {
            try {
                count(period, period.lastStart(today));
            } catch (DataIntegrityViolationException e) {
                log.debug("{} {} was counted by another server", period, period.lastStart(today));
            }
        }
    }

    /** Counts the period of this kind that starts on {@code start}, unless it was counted; true when it counted it. */
    public boolean count(RankingPeriod period, LocalDate start) {
        if (periods.existsByPeriodTypeAndPeriodStart(period, start)) {
            return false;
        }
        var zone = timeZone.zone();
        var from = start.atStartOfDay(zone).toInstant();
        var to = period.end(start).atStartOfDay(zone).toInstant();
        Boolean counted = transactions.execute(status -> {
            var saved = periods.save(new MemberRankingPeriod(period, start));
            var places = new ArrayList<MemberRanking>();
            for (var category : RankingCategory.values()) {
                places.addAll(places(saved.getId(), category, scores.of(category, from, to)));
            }
            rankings.saveAll(places);
            rankings.deleteBefore(period, start);
            periods.deleteBefore(period, start);
            return true;
        });
        return Boolean.TRUE.equals(counted);
    }

    /** Places with shared ranks for ties, up to {@link RankingSettings#MAX_SIZE} (ties at the last place included). */
    static List<MemberRanking> places(Long periodId, RankingCategory category, List<Object[]> rows) {
        var places = new ArrayList<MemberRanking>();
        int rank = 0;
        long previous = Long.MIN_VALUE;
        for (int i = 0; i < rows.size(); i++) {
            long score = ((Number) rows.get(i)[1]).longValue();
            if (score != previous) {
                rank = i + 1;
                previous = score;
            }
            if (rank > RankingSettings.MAX_SIZE) {
                break;
            }
            places.add(new MemberRanking(periodId, category, rank, (Long) rows.get(i)[0], score));
        }
        return places;
    }
}
