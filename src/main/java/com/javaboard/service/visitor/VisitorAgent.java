package com.javaboard.service.visitor;

import com.javaboard.dto.common.HiddenCharacters;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * What a browser's User-Agent says about the visitor: phones and tablets see MOBILE banners (as gnuboard decides), and
 * search engines, link previews and other robots are not counted (banner impressions and clicks, current visitors).
 */
public final class VisitorAgent {

    private static final Pattern MOBILE = Pattern.compile("mobi|android|iphone|ipad|ipod|windows phone|blackberry|opera mini");
    private static final Pattern ROBOT = Pattern.compile(
            "bot|crawl|spider|slurp|preview|facebookexternalhit|embedly|curl|wget|python-requests|httpclient|headless"
                    // Naver's, Daum's and some of Google's and the AI services' robots do not call themselves bots.
                    + "|yeti/|daumoa|\\bdaum/|googleother|google-inspectiontool|mediapartners-google|meta-externalagent"
                    + "|chatgpt-user|claude-user|perplexity-user");

    private static final Pattern ROBOT_NAME = Pattern.compile(
            "[A-Za-z0-9_-]{0,30}(?:bot|crawler|spider)\\b|yeti|daumoa|facebookexternalhit|curl|wget|python-requests|HeadlessChrome",
            Pattern.CASE_INSENSITIVE);

    private VisitorAgent() {
    }

    public static boolean isMobile(String userAgent) {
        return userAgent != null && MOBILE.matcher(userAgent.toLowerCase(Locale.ROOT)).find();
    }

    /** A robot, or no User-Agent at all (browsers always send one). */
    public static boolean isRobot(String userAgent) {
        return userAgent == null || userAgent.isBlank() || ROBOT.matcher(userAgent.toLowerCase(Locale.ROOT)).find();
    }

    /** What a robot calls itself ({@code Googlebot}), letters, digits, {@code -} and {@code _} only; {@code ""} when it does not say. */
    public static String robotName(String userAgent) {
        var named = userAgent == null ? null : ROBOT_NAME.matcher(userAgent);
        return named != null && named.find() ? named.group() : "";
    }

    /** What a User-Agent starts with ({@code python-requests/2.32} → {@code python-requests}), at most {@code max} long. */
    public static String product(String userAgent, int max) {
        return HiddenCharacters.shown(userAgent.strip().split("[/\\s(]", 2)[0], max);
    }

    /**
     * A User-Agent as it is stored (statistics, download history): trimmed, control characters as "?", at most
     * {@code maxLength} characters; {@code ""} when none.
     */
    public static String forStorage(String userAgent, int maxLength) {
        if (userAgent == null) {
            return "";
        }
        var builder = new StringBuilder(Math.min(userAgent.length(), maxLength));
        userAgent.strip().codePoints().limit(maxLength)
                .forEach(c -> builder.appendCodePoint(Character.isISOControl(c) ? '?' : c));
        return builder.toString();
    }
}
