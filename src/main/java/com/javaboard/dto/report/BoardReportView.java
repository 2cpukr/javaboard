package com.javaboard.dto.report;

/**
 * One report in the admin list.
 *
 * @param target      "게시글", "댓글" or "쪽지"
 * @param link        the post (or the comment on it), or {@code null} once it is deleted and for a message
 * @param summary     the start of its title or text when reported
 * @param author      who wrote it ("탈퇴한 회원" once withdrawn or purged)
 * @param authorId    their user id, for the admin page of their posts and comments ({@code null} for a visitor's)
 * @param reason      the reason picked, or "기타"
 * @param detail      what the member typed, or {@code null}
 * @param targetCount how many reports its post or comment has
 * @param status      its {@code ReportStatus} name (OPEN, DONE, NO_ACTION, ON_HOLD)
 * @param statusLabel "미처리", "처리 완료", "조치 불필요" or "보류"
 * @param handler     who set the status last, or {@code null} if nobody has
 * @param handledAt   when, or {@code null}
 * @param falseReport an administrator marked it false (허위신고), a warning to its reporter
 */
public record BoardReportView(Long id, String reportedAt, String board, String target, String link, String summary,
                              String author, Long authorId, String reporter, String reason, String detail, long targetCount,
                              String status, String statusLabel, String handler, String handledAt,
                              boolean falseReport) {
}
