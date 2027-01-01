package com.javaboard.service.analytics.google;

import com.javaboard.dto.analytics.GoogleAnalyticsProperty;
import com.javaboard.dto.analytics.GoogleAnalyticsView;
import com.javaboard.dto.analytics.GoogleAnalyticsView.Day;
import com.javaboard.dto.analytics.GoogleAnalyticsView.Hour;
import com.javaboard.dto.analytics.GoogleAnalyticsView.Post;
import com.javaboard.dto.analytics.GoogleAnalyticsView.Share;
import com.javaboard.dto.analytics.GoogleAnalyticsView.Tile;
import com.javaboard.dto.analytics.GoogleAnalyticsView.WeekDay;
import com.javaboard.dto.common.StackedChart;
import com.javaboard.service.analytics.google.Report.Row;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * Asks Google Analytics for the numbers of the admin screen in two requests, and makes them readable. The days are the
 * property's, whole ones up to yesterday, so a period is compared with an equally long one. Everything a page sent
 * (titles, paths) is what a visitor's browser told Google: text to show, never an address to trust.
 */
@Component
public class GoogleAnalyticsReader {

    private static final String VISITORS = "activeUsers";
    private static final String VIEWS = "screenPageViews";
    private static final String STAY = "userEngagementDuration";
    /** How a post's address ends ({@code /boards/<code>/<number>}), below whatever path the site itself has. */
    private static final Pattern POST_PATH = Pattern.compile("(?:/[\\w.~-]+)*?(/boards/([\\w-]+)/([0-9]{1,18}))/?");
    private static final int POSTS = 6;
    /** Read more than are shown: a post whose title changed has a row for each title. */
    private static final int POST_ROWS = 50;
    private static final int NAMES = 5;
    private static final int REGIONS = 6;
    /** Rows of the reports whose many names become a few kinds. */
    private static final int MANY = 1000;
    private static final int LEVELS = 6;
    private static final int LABELS = 6;
    private static final DateTimeFormatter DAY = DateTimeFormatter.BASIC_ISO_DATE;
    /** Monday first; Google's number of each day counts from Sunday. */
    private static final List<String> WEEK = List.of("월", "화", "수", "목", "금", "토", "일");

    private final GoogleAnalyticsApi api;

    public GoogleAnalyticsReader(GoogleAnalyticsApi api) {
        this.api = api;
    }

    /** Refuses a property the connected account cannot read. */
    public void check(String property) {
        api.reports(property, List.of(Report.of(List.of(Report.range("now", 1, 1)), List.of(), VISITORS)));
    }

    public GoogleAnalyticsView read(String property, int days) {
        var first = api.reports(property, List.of(
                Report.of(List.of(Report.range("now", days, 1), Report.range("before", days * 2, days + 1)), List.of(),
                        VISITORS, "newUsers", VIEWS, STAY),
                Report.of(List.of(Report.range("now", days, 1)), List.of("date"), VISITORS),
                posts(days),
                Report.top(days, MANY, List.of("sessionDefaultChannelGroup", "sessionSource"), VISITORS),
                Report.top(days, MANY, List.of("deviceCategory"), VISITORS)));
        var second = api.reports(property, List.of(
                Report.top(days, MANY, List.of("browser"), VISITORS),
                Report.top(days, MANY, List.of("countryId", "region"), VISITORS),
                Report.of(List.of(Report.range("now", days, 1)), List.of("dayOfWeek", "hour"), VISITORS)));

        var ranges = Report.rows(first.getFirst()).stream().collect(Collectors.toMap(row -> row.names().getLast(), Row::numbers, (a, b) -> a));
        var now = ranges.getOrDefault("now", List.of(0.0, 0.0, 0.0, 0.0));
        var before = ranges.getOrDefault("before", List.of(0.0, 0.0, 0.0, 0.0));
        var byDay = byDay(first.get(1), days);
        var hours = Report.rows(second.get(2));
        return new GoogleAnalyticsView(nameOf(property), days, count(now.get(0), before.get(0)), count(now.get(1), before.get(1)),
                count(now.get(2), before.get(2)), stay(now, before), byDay, chart(byDay),
                topPosts(Report.rows(first.get(2))),
                shares(Report.rows(first.get(3)), row -> GoogleAnalyticsNames.source(row.name(0), row.name(1)), NAMES, GoogleAnalyticsNames.OTHER, List.of()),
                shares(Report.rows(first.get(4)), row -> GoogleAnalyticsNames.device(row.name(0)), NAMES, GoogleAnalyticsNames.OTHER, List.of()),
                shares(Report.rows(second.get(0)), row -> GoogleAnalyticsNames.browser(row.name(0)), NAMES, GoogleAnalyticsNames.OTHER, List.of()),
                shares(Report.rows(second.get(1)), row -> GoogleAnalyticsNames.region(row.name(0), row.name(1)), REGIONS,
                        GoogleAnalyticsNames.ELSEWHERE_IN_KOREA, List.of(GoogleAnalyticsNames.ABROAD, "알 수 없음")),
                week(hours), busiest(hours), Instant.now());
    }

    /** The name the property has at Google; its number when that cannot be told, as the numbers matter more. */
    private String nameOf(String property) {
        try {
            return api.properties().stream().filter(one -> one.id().equals(property)).findFirst().map(GoogleAnalyticsProperty::name).orElse(property);
        } catch (GoogleAnalyticsRefusal refusal) {
            return property;
        }
    }

    private static Map<String, Object> posts(int days) {
        var request = Report.top(days, POST_ROWS, List.of("pagePath", "pageTitle"), VIEWS, STAY, VISITORS);
        request.put("dimensionFilter", Map.of("filter", Map.of("fieldName", "pagePath",
                "stringFilter", Map.of("matchType", "PARTIAL_REGEXP", "value", "/boards/[^/]+/[0-9]+/?$"))));
        return request;
    }

    private static Tile count(double now, double before) {
        return new Tile("%,d".formatted(Math.round(now)), change(now, before));
    }

    private static Tile stay(List<Double> now, List<Double> before) {
        double each = each(now.get(3), now.get(0));
        return new Tile(duration(each), change(each, each(before.get(3), before.get(0))));
    }

    private static double each(double all, double visitors) {
        return visitors > 0 ? all / visitors : 0;
    }

    private static Integer change(double now, double before) {
        return before > 0 ? (int) Math.round((now - before) * 100 / before) : null;
    }

    static String duration(double seconds) {
        long whole = Math.round(seconds);
        return whole < 60 ? whole + "초" : String.format(Locale.ROOT, "%d분 %02d초", whole / 60, whole % 60);
    }

    /** Google leaves out the days without anyone. */
    private static List<Day> byDay(JsonNode report, int days) {
        var visitors = Report.rows(report).stream()
                .collect(Collectors.toMap(row -> row.name(0), row -> row.number(0), Long::sum));
        var today = LocalDate.now(zone(report.path("metadata").path("timeZone").asString("")));
        return today.minusDays(days).datesUntil(today).map(day -> new Day(day, visitors.getOrDefault(DAY.format(day), 0L))).toList();
    }

    private static ZoneId zone(String id) {
        try {
            return ZoneId.of(id);
        } catch (DateTimeException e) {
            return ZoneId.of("Asia/Seoul");
        }
    }

    private static StackedChart chart(List<Day> days) {
        return StackedChart.of(days.stream().map(day -> new StackedChart.Day(day.day().toString().substring(5),
                "%s 방문자 %,d".formatted(day.day(), day.visitors()), day.visitors(), 0)).toList(), 1, "%,d"::formatted,
                Math.ceilDiv(days.size(), LABELS));
    }

    private static List<Post> topPosts(List<Row> rows) {
        var byPath = new LinkedHashMap<String, List<Row>>();
        for (var row : rows) {
            var path = POST_PATH.matcher(row.name(0));
            if (path.matches()) {
                byPath.computeIfAbsent(path.group(1), key -> new ArrayList<>()).add(row);
            }
        }
        return byPath.entrySet().stream()
                .sorted(Comparator.comparingLong((Map.Entry<String, List<Row>> post) -> sum(post.getValue(), 0)).reversed())
                .limit(POSTS).map(post -> post(post.getKey(), post.getValue())).toList();
    }

    /** The title is a page's: {@code 글 - 게시판 | 사이트}, or {@code 게시판 | 사이트} when the site keeps the post's to itself. */
    private static Post post(String path, List<Row> rows) {
        var page = rows.getFirst().name(1);
        var title = page.contains(" | ") ? page.substring(0, page.lastIndexOf(" | ")) : page;
        int board = title.lastIndexOf(" - ");
        var number = path.substring(path.lastIndexOf('/') + 1);
        var stay = duration(each(sum(rows, 1), sum(rows, 2)));
        return board > 0 ? new Post(path, title.substring(0, board), title.substring(board + 3), sum(rows, 0), stay)
                : new Post(path, "글 " + number, title.isBlank() ? null : title, sum(rows, 0), stay);
    }

    private static long sum(Collection<Row> rows, int metric) {
        return rows.stream().mapToLong(row -> row.number(metric)).sum();
    }

    /**
     * The visitors of each kind, most first: {@code most} of them, then the rest together as {@code rest}, then the
     * {@code last} ones, whatever their number.
     */
    private static List<Share> shares(List<Row> rows, Function<Row, String> kind, int most, String rest, List<String> last) {
        var visitors = rows.stream().collect(Collectors.groupingBy(kind, Collectors.summingLong(row -> row.number(0))));
        long all = visitors.values().stream().mapToLong(Long::longValue).sum();
        var shown = new LinkedHashMap<String, Long>();
        visitors.entrySet().stream().filter(entry -> !entry.getKey().equals(rest) && !last.contains(entry.getKey()))
                .sorted(Map.Entry.<String, Long>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                .limit(most).forEach(entry -> shown.put(entry.getKey(), entry.getValue()));
        long apart = last.stream().mapToLong(name -> visitors.getOrDefault(name, 0L)).sum();
        shown.put(rest, all - apart - shown.values().stream().mapToLong(Long::longValue).sum());
        last.forEach(name -> shown.put(name, visitors.getOrDefault(name, 0L)));
        double longest = shown.values().stream().mapToLong(Long::longValue).max().orElse(0);
        return shown.entrySet().stream().filter(entry -> entry.getValue() > 0)
                .map(entry -> new Share(entry.getKey(), entry.getValue(), Math.round(entry.getValue() * 100.0 / all),
                        Math.round(entry.getValue() * 1000 / longest) / 10.0)).toList();
    }

    private static List<WeekDay> week(List<Row> rows) {
        var visitors = rows.stream().collect(Collectors.toMap(row -> slot(row.name(0), row.name(1)), row -> row.number(0), Long::sum));
        long most = visitors.values().stream().mapToLong(Long::longValue).max().orElse(0);
        return IntStream.range(0, WEEK.size()).mapToObj(day -> new WeekDay(WEEK.get(day), IntStream.range(0, 24)
                .mapToObj(hour -> hour(hour, visitors.getOrDefault(day * 24 + hour, 0L), most)).toList())).toList();
    }

    private static Hour hour(int hour, long visitors, long most) {
        return new Hour(hour, visitors, most == 0 ? 0 : (int) Math.min(LEVELS - 1, visitors * LEVELS / most));
    }

    private static String busiest(List<Row> rows) {
        return rows.stream().max(Comparator.comparingLong(row -> row.number(0))).filter(row -> row.number(0) > 0)
                .map(row -> slot(row.name(0), row.name(1))).filter(slot -> slot >= 0)
                .map(slot -> "%s요일 %d시".formatted(WEEK.get(slot / 24), slot % 24)).orElse(null);
    }

    /** The hour of the week, from Monday's first; -1 for a row that names none ({@code (other)}). */
    private static int slot(String dayOfWeek, String hour) {
        try {
            return (Integer.parseInt(dayOfWeek) + 6) % 7 * 24 + Integer.parseInt(hour);
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
