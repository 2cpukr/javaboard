package com.javaboard.service.minigame;

import com.javaboard.dto.minigame.MiniGameRankingView;
import com.javaboard.dto.ranking.RankingView;
import com.javaboard.repository.minigame.MiniGamePlayRepository;
import com.javaboard.service.common.RecentCache;
import com.javaboard.service.common.SharedRanks;
import com.javaboard.service.member.MemberDisplayNames;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The ranking of a mini game, today and last week (user decision 2026-12-29): what members won less what they lost
 * ({@link MiniGamePlays#score}), also when that is below zero, at most {@link #SIZE}. Days and weeks (from Monday) are those of
 * the daily rounds. Administrators and withdrawn members are left out, as in the member rankings. Last week no longer
 * changes, so it is counted once in a while; only the names are read each time.
 */
@Service
public class MiniGameRankings {

    /** Members shown; those with the same points beyond it are left out. */
    static final int SIZE = 10;

    private record Week(String game, LocalDate monday) {
    }

    private final MiniGamePlayRepository plays;
    private final MiniGamePlays days;
    private final MemberDisplayNames names;
    private final RecentCache<Week, List<Object[]>> weeks = new RecentCache<>(50, Duration.ofMinutes(10));

    public MiniGameRankings(MiniGamePlayRepository plays, MiniGamePlays days, MemberDisplayNames names) {
        this.plays = plays;
        this.days = days;
        this.names = names;
    }

    @Transactional(readOnly = true)
    public MiniGameRankingView view(String game) {
        var day = days.today();
        var today = plays.topScores(game, day, day, Limit.of(SIZE));
        var lastWeek = lastWeek(game, MiniGamePlays.lastMonday(day));
        var authors = names.authors(Stream.concat(today.stream(), lastWeek.stream()).map(row -> (Long) row[0])
                .collect(Collectors.toSet()));
        return new MiniGameRankingView(places(today, authors), places(lastWeek, authors));
    }

    /** Forgets last week's places, which are then counted again. */
    public void forget() {
        weeks.removeIf(week -> true);
    }

    private List<Object[]> lastWeek(String game, LocalDate monday) {
        var week = new Week(game, monday);
        return weeks.get(week).orElseGet(() -> {
            var rows = plays.topScores(game, monday, monday.plusDays(6), Limit.of(SIZE));
            weeks.put(week, rows);
            return rows;
        });
    }

    private static List<RankingView.Place> places(List<Object[]> rows, Map<Long, MemberDisplayNames.Author> authors) {
        return SharedRanks.of(rows, SIZE, (rank, userId, score) -> {
            var author = MemberDisplayNames.Author.of(authors, userId);
            return new RankingView.Place(rank, author.name(), author.key(), author.icon(), score);
        });
    }
}
