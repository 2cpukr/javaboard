package com.javaboard.controller.app;

import com.javaboard.dto.app.AppPopularSearchesView;
import com.javaboard.service.search.PopularSearches;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** The search page's popular keywords in the app ({@link PopularSearches}): open to everyone like the web search page. */
@RestController
@Tag(name = "App - Search", description = "회원 앱: 검색")
public class AppSearchController {

    public static final String POPULAR_PATH = "/api/v1/search/popular";

    private final PopularSearches popular;

    public AppSearchController(PopularSearches popular) {
        this.popular = popular;
    }

    @GetMapping(value = POPULAR_PATH, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "인기 검색어", description = "웹 검색 화면(/search)과 같은 목록: 최근 7일 3명 이상이 찾은 검색어, 숨김어·검색 금지어 제외, "
            + "많이 찾은 순. 누구나. 관리자가 끄면(기본) 빈 목록")
    public AppPopularSearchesView popular() {
        return new AppPopularSearchesView(popular.keywords());
    }
}
