package com.javaboard.dto.app;

import com.javaboard.dto.search.SiteSearch;
import com.javaboard.dto.search.SiteSearchView;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/** One page of site search results for the app (the web's /search). */
@Schema(description = "통합 검색 결과 한 페이지")
public record AppSearchPage(
        @Schema(description = "다듬은 검색어(없으면 빈 문자열)") String q,
        @Schema(description = "고른 게시판 id(null이면 전체)") Long board,
        SiteSearch.Sort sort,
        @Schema(description = "검색하지 않은 까닭(너무 짧은 낱말 등, 그대로 보임). 없으면 null") String refusal,
        @Schema(description = "읽을 수 있는 모든 게시판의 결과 수(게시판마다 한도까지 셈)") long total,
        @Schema(description = "한도를 넘은 게시판이 있음: total은 그 이상이고, 마지막 쪽 다음 쪽을 요청하면 더 찾음(stoppedAt이 0일 때)") boolean capped,
        @Schema(description = "검색으로 볼 수 있는 최대 수(사이트 설정). 결과가 더 있어 거기서 멈췄으면 그 수이고, 마지막 쪽에서 \"관리자에게 문의\"를 안내함. 아니면 0")
        int stoppedAt,
        @Schema(description = "결과가 있는 게시판과 그 수") List<SiteSearchView.Tab> tabs,
        @Schema(description = "제목·발췌는 조각 목록(match가 찾은 낱말)") List<SiteSearchView.Result> results,
        int page, int totalPages) {

    public static AppSearchPage of(SiteSearchView view, String refusal) {
        return new AppSearchPage(view.search().query(), view.search().board(), view.search().sort(), refusal, view.total(),
                view.capped(), view.stoppedAt(), view.tabs(), view.results(), view.navigation().current(), view.navigation().total());
    }
}
