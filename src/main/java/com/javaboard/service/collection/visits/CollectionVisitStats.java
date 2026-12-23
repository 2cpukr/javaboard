package com.javaboard.service.collection.visits;

import com.javaboard.domain.collection.CollectionVisitStat.Kind;
import com.javaboard.domain.collection.PostCollection;
import com.javaboard.dto.collection.CollectionRow;
import com.javaboard.dto.collection.CollectionScope;
import com.javaboard.dto.collection.CollectionVisitsView;
import com.javaboard.dto.collection.CollectionVisitsView.Bot;
import com.javaboard.dto.collection.CollectionVisitsView.PostRow;
import com.javaboard.dto.collection.CollectionVisitsView.Source;
import com.javaboard.repository.collection.CollectionVisitStatRepository;
import com.javaboard.repository.collection.CollectionVisitStatRepository.Day;
import com.javaboard.repository.collection.CollectionVisitStatRepository.Sum;
import com.javaboard.service.collection.CollectionItems;
import com.javaboard.service.visitor.SearchBot;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** The visits to a collection as its member sees them ({@link CollectionVisits} counts them, up to 10 seconds late). */
@Service
public class CollectionVisitStats {

    /** The days that everything but the chart adds up. */
    static final int RECENT_DAYS = 30;
    /** Sites shown by name; the rest together. */
    static final int SHOWN_SOURCES = 5;

    private final CollectionVisitStatRepository stats;
    private final CollectionVisits visits;
    private final CollectionItems items;

    public CollectionVisitStats(CollectionVisitStatRepository stats, CollectionVisits visits, CollectionItems items) {
        this.stats = stats;
        this.visits = visits;
        this.items = items;
    }

    /** @param range the chart's days: {@code 7}, {@code 30} (when missing or unknown) or {@code year} */
    @Transactional(readOnly = true)
    public CollectionVisitsView of(PostCollection collection, String range) {
        var today = visits.today();
        var recent = today.minusDays(RECENT_DAYS - 1L);
        var chart = VisitChart.of(range);
        var from = chart.from(today).isBefore(recent) ? chart.from(today) : recent;
        var people = stats.findPeopleSince(collection.getId(), from).stream().collect(Collectors.toMap(Day::day, Day::visits));
        var sums = stats.sumSince(collection.getId(), recent).stream().collect(Collectors.groupingBy(Sum::kind));
        var bots = sums.getOrDefault(Kind.BOT, List.of());
        var sources = sums.getOrDefault(Kind.SOURCE, List.of());
        // Shown by name: the most first; a place that is no site's name (typed in, this site) counts as one of them.
        var named = sources.stream().filter(source -> !source.name().equals(VisitSource.REST)).toList();
        var shown = named.stream().limit(SHOWN_SOURCES).toList();
        return new CollectionVisitsView(people.getOrDefault(today, 0L), people.getOrDefault(today.minusDays(1), 0L),
                people.entrySet().stream().filter(day -> !day.getKey().isBefore(recent)).mapToLong(Map.Entry::getValue).sum(),
                total(bots), chart.draw(people, today), posts(collection, sums),
                shown.stream().map(CollectionVisitStats::source).toList(), named.size() - shown.size(),
                total(sources) - total(shown),
                bots.stream().map(bot -> new Bot(label(bot), bot.visits(), bot.last())).toList());
    }

    private List<PostRow> posts(PostCollection collection, Map<Kind, List<Sum>> sums) {
        var people = sums.getOrDefault(Kind.POST, List.<Sum>of()).stream().collect(Collectors.toMap(Sum::articleId, Sum::visits));
        var bots = sums.getOrDefault(Kind.POST_BOT, List.<Sum>of()).stream().collect(Collectors.groupingBy(Sum::articleId,
                Collectors.mapping(bot -> label(bot) + " " + bot.visits(), Collectors.joining(" · "))));
        return items.rows(collection).stream()
                .filter(row -> people.containsKey(row.articleId()) || bots.containsKey(row.articleId()))
                .map(row -> new PostRow(row.title(), row.path(), people.getOrDefault(row.articleId(), 0L),
                        bots.getOrDefault(row.articleId(), openToRobots(row) ? "" : null)))
                .sorted(Comparator.comparingLong(PostRow::people).reversed()).toList();
    }

    private static boolean openToRobots(CollectionRow row) {
        return row.scope().kind() == CollectionScope.Kind.EVERYONE;
    }

    private static Source source(Sum sum) {
        return switch (sum.name()) {
            case VisitSource.UNKNOWN -> new Source(null, false, sum.visits());
            case VisitSource.HERE -> new Source(null, true, sum.visits());
            default -> new Source(sum.name(), false, sum.visits());
        };
    }

    private static String label(Sum bot) {
        return SearchBot.valueOf(bot.name()).label();
    }

    private static long total(List<Sum> sums) {
        return sums.stream().mapToLong(Sum::visits).sum();
    }
}
