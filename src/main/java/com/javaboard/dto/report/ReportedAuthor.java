package com.javaboard.dto.report;

/**
 * What a report list says beside an author's name.
 *
 * @param joined for how long they have been a member: "2026-12-30 가입, 2일째"
 * @param times  how many times the AI closed something of theirs as an advertisement lately; 0 for never
 * @param paused "24시간 정지 중" while they may not write for it, or {@code null}
 * @param until  until when, or {@code null}
 */
public record ReportedAuthor(String joined, int times, String paused, String until) {
}
