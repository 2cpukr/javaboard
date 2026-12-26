package com.javaboard.service.ratelimit;

import com.javaboard.domain.ratelimit.RateLimitArea;
import com.javaboard.service.system.AdminAlertSpans;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * What the throttling records are narrowed to: one limit, whole days in the service time zone (either end may be null,
 * both included) and an address, typed ({@code ip}: whole, or masked as the screen shows it, {@code 203.0.113.*}) or
 * that of a record ({@code same}, so no link carries an address). A typed one takes the place of a record's. Opened from
 * an admin alert, what caused it instead ({@code alert}).
 */
public record RateLimitLogFilter(RateLimitArea area, LocalDate from, LocalDate to, String ip, Long same,
                                 AdminAlertSpans.Span alert) {

    private static final Pattern MASKED = Pattern.compile("(\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}\\.)\\*");

    public RateLimitLogFilter {
        if (from != null && to != null && from.isAfter(to)) {
            var swap = from;
            from = to;
            to = swap;
        }
        ip = ip == null || ip.isBlank() ? null : ip.strip();
        if (ip != null) {
            same = null;
        }
    }

    /** What {@code alert} tells of: the records of its limit at that time. */
    static RateLimitLogFilter of(AdminAlertSpans.Span alert) {
        return new RateLimitLogFilter(area(alert.key().substring(RateLimitRecorder.ALERT_KEY.length())), null, null, null, null, alert);
    }

    /** The same for the address of the record {@code id} only, whenever it went over any limit. */
    RateLimitLogFilter ofRecord(Long id) {
        return new RateLimitLogFilter(null, null, null, null, id, alert);
    }

    /** The limit named in the address ({@code WEB}, {@code APP}, ...); anything else is all. */
    public static RateLimitArea area(String name) {
        return Arrays.stream(RateLimitArea.values()).filter(area -> area.name().equals(name)).findFirst().orElse(null);
    }

    /** What the addresses start with when a masked one was typed: {@code 203.0.113.} for {@code 203.0.113.*}. */
    Optional<String> maskedStart() {
        var matcher = MASKED.matcher(ip == null ? "" : ip);
        return matcher.matches() ? Optional.of(matcher.group(1)) : Optional.empty();
    }

    public boolean isEmpty() {
        return area == null && from == null && to == null && ip == null && same == null && alert == null;
    }

    /** The screen's address keeping this filter, for the page links. */
    public String link() {
        return alert == null ? link(ip, same) : RateLimitLogQueryService.PATH + "?alert=" + alert.id();
    }

    /** The same limit and days for the address of the record {@code id}; from an alert, all of the address's. */
    public String linkOf(Long id) {
        return alert == null ? link(null, id) : RateLimitLogQueryService.PATH + "?same=" + id;
    }

    private String link(String ip, Long same) {
        var parts = new ArrayList<String>();
        if (area != null) {
            parts.add("area=" + area.name());
        }
        if (from != null) {
            parts.add("from=" + from);
        }
        if (to != null) {
            parts.add("to=" + to);
        }
        if (ip != null) {
            parts.add("ip=" + URLEncoder.encode(ip, StandardCharsets.UTF_8));
        }
        if (same != null) {
            parts.add("same=" + same);
        }
        return RateLimitLogQueryService.PATH + (parts.isEmpty() ? "" : "?" + String.join("&", parts));
    }
}
