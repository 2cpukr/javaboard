package com.javaboard.dto.audit;

import com.javaboard.dto.common.SearchWords;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.regex.Pattern;

/**
 * What an audit log screen is narrowed to: words found in the account, IP, action or what it went to ({@code q}),
 * days in the service time zone ({@code from}, {@code to}, both included, either may be left out), and on the
 * security log only successes or only failures ({@code outcome}), one action exactly ({@code action}, e.g. a click
 * on its badge) and the last hours up to now ({@code hours}, e.g. the dashboard's "최근 24시간" cards). Nothing set
 * shows every row.
 *
 * @param success true for successes only, false for failures only, null for both
 * @param action  an action name ({@code LOGIN_FAILURE}), or empty for every action
 * @param hours   only rows of the last so many hours (1..{@value #MAX_HOURS}), or null
 * @param member  only the rows of the account with this id (a link from the member list, which names no one), or null;
 *                words typed in the form take its place
 * @param same    only the rows from the IP address of the row with this id (a link that does not name the address), or
 *                null; words typed in the form take its place too
 */
public record AuditLogFilter(String query, LocalDate from, LocalDate to, Boolean success, String action, Integer hours,
                             Long member, Long same) {

    /** Longest query kept; the rest is cut off. */
    public static final int MAX_QUERY = 50;
    public static final String SUCCESS = "success";
    public static final String FAILURE = "failure";
    /** Longest window of {@code hours}: 30 days. */
    public static final int MAX_HOURS = 720;
    private static final Pattern ACTION = Pattern.compile("[A-Z][A-Z_]{0,49}");

    public static final AuditLogFilter NONE = new AuditLogFilter("", null, null, null, "", null, null, null);

    public AuditLogFilter {
        query = query == null ? "" : query.strip();
        if (query.length() > MAX_QUERY) {
            query = query.substring(0, MAX_QUERY);
        }
        if (from != null && to != null && from.isAfter(to)) {
            var swap = from;
            from = to;
            to = swap;
        }
        action = action == null || !ACTION.matcher(action.strip()).matches() ? "" : action.strip();
        if (hours != null && (hours < 1 || hours > MAX_HOURS)) {
            hours = null;
        }
        if (!query.isEmpty()) {
            member = null;
            same = null;
        }
    }

    /** From request parameters; an outcome other than {@value #SUCCESS} or {@value #FAILURE} means both. */
    public static AuditLogFilter of(String query, LocalDate from, LocalDate to, String outcome, String action,
                                    Integer hours, Long member, Long same) {
        return new AuditLogFilter(query, from, to, SUCCESS.equals(outcome) ? Boolean.TRUE
                : FAILURE.equals(outcome) ? Boolean.FALSE : null, action, hours, member, same);
    }

    public boolean isEmpty() {
        return query.isEmpty() && from == null && to == null && success == null && action.isEmpty() && hours == null
                && member == null && same == null;
    }

    /** This filter without the outcome (screens whose rows have none). */
    public AuditLogFilter withoutOutcome() {
        return new AuditLogFilter(query, from, to, null, action, hours, member, same);
    }

    /** This filter showing only {@code name}, for a click on an action badge. */
    public AuditLogFilter withAction(String name) {
        return new AuditLogFilter(query, from, to, success, name, hours, member, same);
    }

    public SearchWords words() {
        return SearchWords.of(query);
    }

    /** {@value #SUCCESS}, {@value #FAILURE} or empty, for the form. */
    public String outcome() {
        return success == null ? "" : success ? SUCCESS : FAILURE;
    }

    /** The screen's address keeping this filter, for the page links, e.g. {@code /admin/security-logs?outcome=failure}. */
    public String link(String path) {
        var parts = new ArrayList<String>();
        if (!query.isEmpty()) {
            parts.add("q=" + URLEncoder.encode(query, StandardCharsets.UTF_8));
        }
        if (from != null) {
            parts.add("from=" + from);
        }
        if (to != null) {
            parts.add("to=" + to);
        }
        if (success != null) {
            parts.add("outcome=" + outcome());
        }
        if (!action.isEmpty()) {
            parts.add("action=" + action);
        }
        if (hours != null) {
            parts.add("hours=" + hours);
        }
        if (member != null) {
            parts.add("member=" + member);
        }
        if (same != null) {
            parts.add("same=" + same);
        }
        return parts.isEmpty() ? path : path + "?" + String.join("&", parts);
    }
}
