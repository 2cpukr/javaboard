package com.javaboard.dto.app;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/** The search page's popular keywords for the app, most searched first, without rank numbers (the web shows none either). */
@Schema(description = "인기 검색어(웹 검색 화면과 같은 목록)")
public record AppPopularSearchesView(
        @Schema(description = "검색어, 많이 찾은 순. 관리자가 끄면(search.popular_size 0) 빈 목록", example = "[\"망고빙수\"]")
        List<String> keywords) {
}
