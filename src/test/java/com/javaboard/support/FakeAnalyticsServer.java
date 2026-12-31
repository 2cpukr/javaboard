package com.javaboard.support;

import tools.jackson.databind.JsonNode;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.IntStream;

/**
 * Stands in for the Google Analytics Data API with the numbers of a small site: {@link #PROPERTY} answers, any other
 * property is refused as one the account may not view; {@link #failWith} makes every report fail.
 */
public final class FakeAnalyticsServer extends FakeGoogle {

    public static final String PROPERTY = "123456789";
    private static final int[] BY_HOUR = {14, 8, 5, 3, 3, 4, 8, 18, 38, 56, 62, 58, 54, 60, 64, 63, 60, 52, 44, 46, 58, 70, 62, 34};
    /** Sunday first, as Google counts. */
    private static final int[] BY_DAY = {62, 100, 105, 110, 104, 96, 66};

    /** The batches asked for. */
    public final List<JsonNode> batches = new CopyOnWriteArrayList<>();
    /** The status and body of every answer; {@code null}: the numbers. */
    private volatile Map.Entry<Integer, String> failure;

    public FakeAnalyticsServer() {
        super("javaboard-ga", "https://www.googleapis.com/auth/analytics.readonly");
        answer("/v1beta/properties/", exchange -> {
            var asked = json.readTree(exchange.getRequestBody().readAllBytes());
            batches.add(asked);
            var failing = failure;
            if (failing != null) {
                send(exchange, failing.getKey(), failing.getValue());
            } else if (!exchange.getRequestURI().getPath().equals("/v1beta/properties/" + PROPERTY + ":batchRunReports")) {
                send(exchange, 403, "{\"error\":{\"code\":403,\"message\":\"User does not have sufficient permissions\",\"status\":\"PERMISSION_DENIED\"}}");
            } else {
                var reports = asked.path("requests").values().stream().map(FakeAnalyticsServer::report).toList();
                send(exchange, 200, json.writeValueAsString(Map.of("reports", reports)));
            }
        });
    }

    public void failWith(int status, String body) {
        failure = Map.entry(status, body);
    }

    public void answerAgain() {
        failure = null;
    }

    private static Map<String, Object> report(JsonNode asked) {
        var dimensions = String.join(",", asked.path("dimensions").values().stream().map(name -> name.path("name").asString()).toList());
        int days = Integer.parseInt(asked.path("dateRanges").get(0).path("startDate").asString().replace("daysAgo", ""));
        var rows = switch (dimensions) {
            case "" -> asked.path("dateRanges").size() < 2 ? List.of(row("", 5))
                    : List.of(row("now", 24000, 9840, 96400, 6192000), row("before", 22222, 8786, 91810, 5911052));
            case "date" -> dates(days);
            case "pagePath,pageTitle" -> List.of(
                    row("/boards/free/101|중고 서버 랙 처음 살 때 확인할 것 - 자유게시판 | 사이트", 2000, 384000, 2000),
                    row("/boards/review/77|NAS 전기 요금 <b>한 달</b> 재 봤습니다 - 사용기 | 사이트", 1876, 459620, 1876),
                    row("/boards/qna/52|Proxmox 백업이 자꾸 멈춥니다 - Q&A | 사이트", 1522, 255696, 1522),
                    row("/boards/members/9|회원 게시판 | 사이트", 1310, 68120, 1310),
                    row("/boards/free/101|중고 서버 랙 살 때 - 자유게시판 | 사이트", 140, 26880, 140),
                    row("//evil.example/boards/free/1|가짜 - 자유게시판 | 사이트", 90, 90, 90),
                    row("/boards/tips/3|ECC 메모리 구분하는 법 - 팁 | 사이트", 72, 10080, 72));
            case "sessionDefaultChannelGroup,sessionSource" -> List.of(row("Organic Search|google", 9120), row("Direct|(direct)", 6480),
                    row("Organic Search|naver", 4500), row("Referral|m.search.naver.com", 60), row("Referral|news.hada.io", 2160),
                    row("Organic Social|t.co", 1200), row("Unassigned|(not set)", 480));
            case "deviceCategory" -> List.of(row("mobile", 13440), row("desktop", 9840), row("tablet", 720));
            case "browser" -> List.of(row("Chrome", 12960), row("Safari", 4800), row("Samsung Internet", 3360), row("Edge", 1920),
                    row("Whale Browser", 600), row("Opera", 200), row("SeaMonkey", 160));
            case "countryId,region" -> List.of(row("KR|Seoul", 8640), row("KR|Gyeonggi-do", 6000), row("KR|Busan", 1680), row("KR|Incheon", 1440),
                    row("KR|Daegu", 1200), row("KR|Daejeon", 960), row("KR|North Gyeongsang", 900), row("KR|Jeonbuk State", 700),
                    row("KR|(not set)", 1520), row("US|California", 700), row("JP|Tokyo", 260));
            case "dayOfWeek,hour" -> IntStream.range(0, 7 * 24).mapToObj(at -> row(at / 24 + "|%02d".formatted(at % 24),
                    BY_DAY[at / 24] * BY_HOUR[at % 24] / 10)).toList();
            default -> throw new IllegalArgumentException(dimensions);
        };
        return Map.of("rows", rows, "metadata", Map.of("timeZone", "Asia/Seoul"));
    }

    /** Google leaves out a day without anyone: the one before yesterday. */
    private static List<Map<String, Object>> dates(int days) {
        var today = LocalDate.now(ZoneId.of("Asia/Seoul"));
        var rows = new ArrayList<Map<String, Object>>();
        for (int ago = days; ago > 0; ago--) {
            var day = today.minusDays(ago);
            if (ago != 2) {
                rows.add(row(day.format(DateTimeFormatter.BASIC_ISO_DATE), ago == 1 ? 1042 : 1000 + BY_DAY[day.getDayOfWeek().getValue() % 7] * 4 + ago % 5 * 30));
            }
        }
        return rows;
    }

    private static Map<String, Object> row(String names, long... numbers) {
        return Map.of("dimensionValues", names.isEmpty() ? List.of() : Arrays.stream(names.split("\\|", names.contains("/boards/") ? 2 : 0))
                        .map(name -> Map.of("value", name)).toList(),
                "metricValues", Arrays.stream(numbers).mapToObj(number -> Map.of("value", String.valueOf(number))).toList());
    }
}
