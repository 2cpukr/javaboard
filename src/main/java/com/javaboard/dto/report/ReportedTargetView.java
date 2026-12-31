package com.javaboard.dto.report;

import com.javaboard.domain.report.ReportStatus;

import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * One reported post, comment or message in a report list, with everyone who reported it: they are handled together.
 *
 * @param id         its newest report, which the list's buttons name
 * @param reportedAt when that one was made
 * @param board      its board's name, the kind of what is outside the boards, or {@code null} for a message
 * @param target     "게시글", "댓글", "쪽지", or what one outside the boards is now
 * @param link       the post (or the comment on it), or {@code null} once it is deleted and for a message
 * @param summary    the start of its title or text when reported
 * @param author     who wrote it ("탈퇴한 회원" once withdrawn or purged)
 * @param authorId   their user id, for the admin page of their posts and comments ({@code null} for a visitor's)
 * @param member     what is said beside the author's name, or {@code null} for who is no member
 * @param count      how many reports it has
 * @param reasons    why it was reported, newest first
 * @param status     where handling it stands
 * @param takesDown  처리 완료 takes it down ("삭제")
 * @param closed     whether it is closed as secret now, {@code null} when it cannot be closed or opened
 * @param ofBoard    on a board (or a message): its handling can also be put on hold
 * @param handler    who set the status last, or {@code null} if nobody has
 * @param handledAt  when, or {@code null}
 */
public record ReportedTargetView(Long id, String reportedAt, String board, String target, String link, String summary,
                                 String author, Long authorId, ReportedAuthor member, long count, List<Reason> reasons, ReportStatus status,
                                 boolean takesDown, Boolean closed, boolean ofBoard, String handler, String handledAt) {

    /**
     * One reason (or "기타") with what was typed ({@code null} for nothing), and the members who reported it so.
     *
     * @param objected the author answered the AI's reason with "광고가 아닙니다", which the lists show in a box of its own
     */
    public record Reason(String reason, String detail, boolean objected, List<Reporter> reporters) {
    }

    /**
     * @param id          their report
     * @param falseReport an administrator marked it false (허위신고), a warning to the reporter
     * @param ai          the site's AI made it, so there is nobody to warn
     */
    public record Reporter(Long id, String name, boolean falseReport, boolean ai) {
    }

    /** The post or comment (or its board) is no longer there. */
    public boolean gone() {
        return link == null && board != null;
    }

    /** What it can be set to, in the order of the lists' buttons: every status but its own, 처리 완료 last; a closed one is only taken down. */
    public List<ReportStatus> choices() {
        if (closed != null) {
            return closed ? List.of(ReportStatus.DONE) : Stream.of(ReportStatus.DONE, ReportStatus.NO_ACTION, ReportStatus.OPEN)
                    .filter(choice -> choice != status).toList();
        }
        return Stream.of(ReportStatus.OPEN, ReportStatus.ON_HOLD, ReportStatus.NO_ACTION, ReportStatus.DONE)
                .filter(choice -> choice != status && (ofBoard || choice != ReportStatus.ON_HOLD)).toList();
    }

    /** Its reports closed it, and no administrator has looked at that yet. */
    public boolean toConfirm() {
        return Boolean.TRUE.equals(closed) && status == ReportStatus.OPEN;
    }

    /** The reporters' names, the first {@code most} of them: "하늘, 도로시 외 3명". */
    public String reporterNames(int most) {
        var names = reasons.stream().flatMap(reason -> reason.reporters().stream()).map(Reporter::name).limit(most)
                .collect(Collectors.joining(", "));
        return count > most ? names + " 외 " + (count - most) + "명" : names;
    }

    /** How many reports are not among the {@link #reasons()} (a post reported very many times). */
    public long left() {
        return count - reasons.stream().mapToLong(reason -> reason.reporters().size()).sum();
    }
}
