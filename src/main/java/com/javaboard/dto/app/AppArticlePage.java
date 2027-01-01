package com.javaboard.dto.app;

import com.javaboard.dto.board.ArticleListView;
import com.javaboard.dto.board.ArticleRow;
import com.javaboard.dto.board.RowBadge;
import com.javaboard.service.board.ArticleQueryService.RecentArticle;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;
import java.util.Map;

/**
 * One page of a board's list for the app: the group and site-wide notices of other boards ({@code globalNotices},
 * each with its own board, every page while not searching), the board's own notices (first page, not searching) and
 * posts.
 */
@Schema(description = "글 목록 한 페이지")
public record AppArticlePage(
        @Schema(description = "그룹·전체 공지(다른 게시판의 글, boardCode로 열기). 검색 중이 아니면 페이지마다, 게시판 공지 위에")
        List<RecentArticle> globalNotices,
        List<ArticleRow> notices,
        @Schema(description = "공지 바로 아래에 \"광고\" 표시를 붙여 보일 글(첫 쪽, 검색 중이 아닐 때). 사이트가 광고를 두지 않으면 빈 목록. rows의 제자리에도 그대로 있음")
        List<ArticleRow> top, List<ArticleRow> rows, long total,
        @Schema(description = "검색 결과가 센 것보다 많음: total은 그 이상이고, 마지막 쪽 다음 쪽을 요청하면 더 찾음(stoppedAt이 0일 때). 검색이 아니면 false")
        boolean capped,
        @Schema(description = "검색으로 볼 수 있는 최대 수(사이트 설정). 결과가 더 있어 거기서 멈췄으면 그 수이고, 마지막 쪽에서 \"관리자에게 문의\"를 안내함. 아니면 0")
        int stoppedAt,
        int page, int totalPages,
        @Schema(description = "스킨이 목록의 글에 붙이는 표시(글 id → text, done, letter): 질문답변 채택, 장터 거래 상태, 구인 마감, 문의 답변 대기·완료. letter가 있으면 지나간 글: 제목 앞 상자의 글자이고 줄을 흐리게(중고장터). 없으면 빈 값")
        Map<Long, RowBadge> badges,
        @Schema(description = "사진 목록 스킨(gallery)의 글마다 첫 사진 주소(글 id → 주소, 토큰으로 받고 ?size=small이면 작은 사본). "
                + "읽기 권한이 없거나 비밀글·차단한 회원의 글이면 없음. 다른 스킨은 빈 값")
        Map<Long, String> pictures) {

    public static AppArticlePage of(List<RecentArticle> globalNotices, ArticleListView list) {
        return new AppArticlePage(globalNotices, list.notices(), list.top(), list.rows(), list.total(), list.capped(), list.stoppedAt(), list.navigation().current(),
                list.navigation().total(), Map.of(), Map.of());
    }

    public AppArticlePage withBadges(Map<Long, RowBadge> shown) {
        return new AppArticlePage(globalNotices, notices, top, rows, total, capped, stoppedAt, page, totalPages, shown, pictures);
    }

    public AppArticlePage withPictures(Map<Long, String> shown) {
        return new AppArticlePage(globalNotices, notices, top, rows, total, capped, stoppedAt, page, totalPages, badges, shown);
    }
}
