package com.javaboard.dto.app;

import com.javaboard.dto.member.MyBoardActivity;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/** One page of the member's posts, comments or scraps for the app, with the boards they are on. */
@Schema(description = "내 글·내 댓글·스크랩 한 페이지")
public record AppActivityPage(
        @Schema(description = "고른 게시판 id(null이면 전체)") Long board,
        @Schema(description = "게시판별 수(이 게시판만 보기에 씀)") List<MyBoardActivity.Tab> tabs,
        @Schema(description = "고른 게시판 글의 상태별 수(중고장터의 판매중·보류·끝남, 없으면 빈 목록)") List<MyBoardActivity.StateTab> states,
        @Schema(description = "고른 상태의 key(null이면 모두)") String state,
        @Schema(description = "글(commentId·text 없음), 댓글(text), 스크랩(scrapId)") List<MyBoardActivity.Row> rows,
        long total, int page, int totalPages,
        @Schema(description = "스크랩 제목 검색어(없으면 빈 문자열)") String q) {

    public static AppActivityPage of(MyBoardActivity activity) {
        return new AppActivityPage(activity.filter().board(), activity.tabs(), activity.states(),
                activity.filter().state(), activity.rows(), activity.total(),
                activity.navigation().current(), activity.navigation().total(), activity.filter().query());
    }
}
