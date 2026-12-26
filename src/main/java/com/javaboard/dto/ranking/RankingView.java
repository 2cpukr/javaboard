package com.javaboard.dto.ranking;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/** The member rankings of the last finished week or month (회원순위), for the page and the app. */
@Schema(description = "회원순위(지난주 또는 지난달)")
public record RankingView(
        @Schema(description = "기간 종류", example = "week") String period,
        @Schema(description = "기간 이름", example = "지난주") String label,
        @Schema(description = "첫날(사이트 시간대), 아직 집계 전이면 null", example = "2026-12-07") String from,
        @Schema(description = "마지막 날", example = "2026-12-13") String to,
        @Schema(description = "순위 목록: 포인트, 게시글, 댓글 순") List<Board> boards) {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("M월 d일", Locale.KOREAN);

    /** The first and the last day in words, for the page; {@code null} before the first count. */
    public String dates() {
        return from == null ? null : DAY.format(LocalDate.parse(from)) + " ~ " + DAY.format(LocalDate.parse(to));
    }

    /** Nobody has a place in any list. */
    public boolean nobody() {
        return boards.stream().allMatch(board -> board.places().isEmpty());
    }

    /** One list (포인트, 게시글, 댓글). */
    public record Board(@Schema(description = "종류", example = "points") String category,
                        @Schema(description = "이름", example = "포인트") String label,
                        @Schema(description = "단위", example = "점") String unit,
                        List<Place> places) {
    }

    /** One place; members with the same score share a rank. */
    public record Place(@Schema(description = "순위(동점은 같은 순위)", example = "1") int rank,
                        @Schema(description = "닉네임(탈퇴했으면 탈퇴한 회원)") String name,
                        @Schema(description = "회원 공개 ID(회원 메뉴용), 없으면 null") String key,
                        @Schema(description = "닉네임 아이콘 주소, 없으면 null") String icon,
                        @Schema(description = "점수(포인트 또는 개수)", example = "120") long score) {
    }
}
