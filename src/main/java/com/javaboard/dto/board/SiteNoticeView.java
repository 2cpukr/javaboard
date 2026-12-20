package com.javaboard.dto.board;

/**
 * A site-wide notice (전체 공지) on the administrators' notice screen.
 *
 * @param startsAt datetime-local value in the service time zone, empty for at once
 * @param endsAt   the same for the end, empty for no end
 * @param label    its period as shown ("12-20 15:00 ~ 12-31 18:00", "지금부터 ~ 내릴 때까지")
 */
public record SiteNoticeView(String startsAt, String endsAt, String label) {
}
