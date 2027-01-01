package com.javaboard.service.member.signin;

import java.util.List;
import java.util.Locale;

/**
 * A short, readable name for a User-Agent header, such as "Chrome, Windows" or "Safari, iPhone", for a member's
 * sign-in history. Only the common browsers and systems are named; anything else is "기타". The order of the checks
 * matters: Edge and Opera also say Chrome, and Chrome also says Safari.
 */
public final class UserAgentSummary {

    private record Mark(String token, String name) {
    }

    private static final List<Mark> BROWSERS = List.of(
            new Mark("edg/", "Edge"), new Mark("opr/", "Opera"), new Mark("samsungbrowser/", "삼성 인터넷"),
            new Mark("whale/", "Whale"), new Mark("kakaotalk", "카카오톡"), new Mark("naver(inapp", "네이버 앱"),
            new Mark("firefox/", "Firefox"), new Mark("fxios/", "Firefox"), new Mark("crios/", "Chrome"),
            new Mark("chrome/", "Chrome"), new Mark("safari/", "Safari"), new Mark("dart:io", "javaboard 앱"),
            new Mark("okhttp", "앱"), new Mark("curl/", "curl"));

    private static final List<Mark> SYSTEMS = List.of(
            new Mark("iphone", "iPhone"), new Mark("ipad", "iPad"), new Mark("android", "Android"),
            new Mark("windows", "Windows"), new Mark("mac os x", "macOS"), new Mark("cros", "ChromeOS"),
            new Mark("linux", "Linux"));

    private UserAgentSummary() {
    }

    public static String of(String userAgent) {
        if (userAgent == null || userAgent.isBlank()) {
            return "알 수 없음";
        }
        var text = userAgent.toLowerCase(Locale.ROOT);
        String browser = find(BROWSERS, text);
        String system = find(SYSTEMS, text);
        if (browser == null && system == null) {
            return "기타";
        }
        if (browser == null || system == null) {
            return browser != null ? browser : system;
        }
        return browser + ", " + system;
    }

    /** {@link #of} without the system, where there is little room: "Chrome". */
    public static String browser(String userAgent) {
        return of(userAgent).split(", ")[0];
    }

    /** Whether it is a phone's or a tablet's. */
    public static boolean phone(String userAgent) {
        var text = userAgent == null ? "" : userAgent.toLowerCase(Locale.ROOT);
        return text.contains("iphone") || text.contains("ipad") || text.contains("android");
    }

    private static String find(List<Mark> marks, String text) {
        return marks.stream().filter(mark -> text.contains(mark.token())).map(Mark::name).findFirst().orElse(null);
    }
}
