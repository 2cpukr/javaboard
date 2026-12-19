package com.javaboard.service.ranking;

import com.javaboard.domain.ranking.MemberRanking;
import com.javaboard.domain.ranking.RankingCategory;
import com.javaboard.domain.ranking.RankingPeriod;
import com.javaboard.dto.ranking.RankingView;
import com.javaboard.repository.ranking.MemberRankingPeriodRepository;
import com.javaboard.repository.ranking.MemberRankingRepository;
import com.javaboard.service.member.MemberDisplayNames;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * Reads the saved member rankings (RankingBuilder) of the last week or month: the places up to the shown size
 * ({@link RankingSettings}), named as members are named now (MemberDisplayNames: one query for all names). Three
 * queries a page, nothing counted.
 */
@Service
public class RankingQueryService {

    private final MemberRankingPeriodRepository periods;
    private final MemberRankingRepository rankings;
    private final MemberDisplayNames names;
    private final RankingSettings settings;

    public RankingQueryService(MemberRankingPeriodRepository periods, MemberRankingRepository rankings,
                               MemberDisplayNames names, RankingSettings settings) {
        this.periods = periods;
        this.rankings = rankings;
        this.names = names;
        this.settings = settings;
    }

    @Transactional(readOnly = true)
    public RankingView view(RankingPeriod period) {
        var counted = periods.findFirstByPeriodTypeOrderByPeriodStartDesc(period);
        List<MemberRanking> places = counted.map(p -> rankings.findPlaces(p.getId(), settings.size())).orElse(List.of());
        var authors = names.authors(places.stream().map(MemberRanking::getUserId).collect(Collectors.toSet()));
        var boards = new ArrayList<RankingView.Board>();
        for (var category : RankingCategory.values()) {
            var list = places.stream().filter(place -> place.getCategory() == category).map(place -> {
                var author = MemberDisplayNames.Author.of(authors, place.getUserId());
                return new RankingView.Place(place.getRankNo(), author.name(), author.key(), author.icon(),
                        place.getScore());
            }).toList();
            boards.add(new RankingView.Board(category.name().toLowerCase(Locale.ROOT), category.label(), category.unit(),
                    list));
        }
        var start = counted.map(p -> p.getPeriodStart()).orElse(null);
        return new RankingView(period.name().toLowerCase(Locale.ROOT), period.label(),
                start == null ? null : start.toString(), start == null ? null : period.end(start).minusDays(1).toString(),
                boards);
    }

    /** The period named in an address ({@code week}, {@code month}); week when unknown. */
    public static RankingPeriod period(String name) {
        return "month".equalsIgnoreCase(name) ? RankingPeriod.MONTH : RankingPeriod.WEEK;
    }
}
