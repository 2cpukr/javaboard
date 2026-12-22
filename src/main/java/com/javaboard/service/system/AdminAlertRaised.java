package com.javaboard.service.system;

/**
 * Published by {@link AdminAlerts#raise} after the alert is written: the {@code occurrence}-th time (1 opened it).
 * {@code tell} when it is news: the alert opened, came back after {@link AdminAlerts#QUIET}, or has gone on for another
 * day, so a repeat no administrator has confirmed neither floods nor stays silent. Listeners (e.g. emergency alerts)
 * must not throw.
 */
public record AdminAlertRaised(Long id, String kind, String key, String title, String message, int occurrence,
                               boolean tell) {

    /** How the alerts sent on {@link #tell} repeat, for the descriptions administrators read. */
    public static final String REPEATS = "같은 일은 2시간 넘게 조용하다 다시 생기거나 하루 넘게 이어질 때만 다시 보냅니다.";

    /** One message per time it is told, however many servers hear of it. */
    public String dedupeKey() {
        return "admin-alert:" + id + ":" + occurrence;
    }
}
