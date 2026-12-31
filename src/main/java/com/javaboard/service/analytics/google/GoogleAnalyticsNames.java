package com.javaboard.service.analytics.google;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Google's names of where visitors come from and what with, in the words of the admin screen. */
final class GoogleAnalyticsNames {

    static final String OTHER = "그 밖";
    static final String ABROAD = "해외";
    static final String ELSEWHERE_IN_KOREA = "그 밖 국내";

    private static final Map<String, String> DEVICES = Map.of("mobile", "휴대폰", "desktop", "PC", "tablet", "태블릿", "smart tv", "TV");
    private static final Map<String, String> BROWSERS = Map.of("chrome", "크롬", "safari", "사파리", "samsung internet", "삼성 인터넷",
            "edge", "엣지", "firefox", "파이어폭스", "whale browser", "웨일", "opera", "오페라",
            "safari (in-app)", "앱 속 브라우저", "android webview", "앱 속 브라우저");

    /** What a region's English name holds, whichever of its spellings Google uses ("Gyeonggi-do", "North Jeolla", "Jeonbuk State"). */
    private record Region(String name, List<String> spellings) {
    }

    private static final List<Region> REGIONS = List.of(
            korean("서울", "seoul"), korean("부산", "busan"), korean("대구", "daegu"), korean("인천", "incheon"),
            korean("광주", "gwangju"), korean("대전", "daejeon"), korean("울산", "ulsan"), korean("세종", "sejong"),
            korean("경기", "gyeonggi"), korean("강원", "gangwon"),
            korean("충북", "chungcheongbuk", "north chungcheong", "chungbuk"),
            korean("충남", "chungcheongnam", "south chungcheong", "chungnam"),
            korean("전북", "jeollabuk", "north jeolla", "jeonbuk"), korean("전남", "jeollanam", "south jeolla", "jeonnam"),
            korean("경북", "gyeongsangbuk", "north gyeongsang", "gyeongbuk"),
            korean("경남", "gyeongsangnam", "south gyeongsang", "gyeongnam"), korean("제주", "jeju"));

    private GoogleAnalyticsNames() {
    }

    private static Region korean(String name, String... spellings) {
        return new Region(name, List.of(spellings));
    }

    static String device(String category) {
        return DEVICES.getOrDefault(lower(category), OTHER);
    }

    static String browser(String browser) {
        return BROWSERS.getOrDefault(lower(browser), OTHER);
    }

    /** A province or large city of Korea, or that it is another country's. */
    static String region(String countryId, String region) {
        if (!"KR".equals(countryId)) {
            return countryId.length() == 2 ? ABROAD : "알 수 없음";
        }
        var name = lower(region);
        return REGIONS.stream().filter(known -> known.spellings().stream().anyMatch(name::contains))
                .map(Region::name).findFirst().orElse(ELSEWHERE_IN_KOREA);
    }

    /** Where a visit came from, by Google's channel group and the site or service named as its source. */
    static String source(String channel, String source) {
        var from = lower(source);
        var group = lower(channel);
        if (group.contains("search") || from.contains("search.naver")) {
            return from.contains("google") ? "구글 검색" : from.contains("naver") ? "네이버 검색"
                    : from.contains("daum") ? "다음 검색" : "다른 검색";
        }
        if (group.contains("social") || group.contains("video")) {
            return "SNS";
        }
        return switch (group) {
            case "direct" -> "직접 방문";
            case "referral" -> "다른 사이트 링크";
            default -> OTHER;
        };
    }

    private static String lower(String text) {
        return text.toLowerCase(Locale.ROOT);
    }
}
