package com.javaboard.controller.app.site;

import com.javaboard.dto.app.AppPopularSearchesView;
import com.javaboard.dto.app.AppSearchPage;
import com.javaboard.dto.search.SiteSearch;
import com.javaboard.service.search.PopularSearches;
import com.javaboard.service.search.SearchQueries;
import com.javaboard.service.search.SiteSearchService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Site search in the app, the web's /search ({@link SiteSearchService}: only boards the member may read, counted in
 * the search statistics the same way) and its popular keywords ({@link PopularSearches}): open to everyone.
 */
@RestController
@Tag(name = "App - Search", description = "회원 앱: 검색")
public class AppSearchController {

    public static final String POPULAR_PATH = "/api/v1/search/popular";

    public static final String PATH = "/api/v1/search";

    private final PopularSearches popular;
    private final SiteSearchService search;
    private final SearchQueries searchQueries;

    public AppSearchController(PopularSearches popular, SiteSearchService search, SearchQueries searchQueries) {
        this.popular = popular;
        this.search = search;
        this.searchQueries = searchQueries;
    }

    @GetMapping(value = PATH, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "통합 검색", description = "웹 /search와 같음: q의 낱말이 모두 든 글(제목·내용·댓글)을 읽을 수 있는 게시판에서 찾음. "
            + "board(게시판 id, 없으면 전체), sort(RELEVANCE 정확도순·RECENT 최신순). 낱말이 너무 짧으면 결과 없이 refusal에 까닭. 누구나")
    public AppSearchPage search(@RequestParam(required = false) String q, @RequestParam(required = false) Long board,
                                @RequestParam(required = false) SiteSearch.Sort sort,
                                @RequestParam(defaultValue = "1") int page, Authentication authentication,
                                HttpServletRequest request) {
        var checked = searchQueries.site(q, board, sort);
        var result = search.search(authentication, checked.search(), page);
        searchQueries.recordSite(checked.search(), page, result.total(), request, authentication);
        return AppSearchPage.of(result, checked.refusal());
    }

    @GetMapping(value = POPULAR_PATH, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "인기 검색어", description = "웹 검색 화면(/search)과 같은 목록: 최근 7일 3명 이상이 찾은 검색어, 숨김어·검색 금지어 제외, "
            + "많이 찾은 순. 누구나. 관리자가 끄면(기본) 빈 목록")
    public AppPopularSearchesView popular() {
        return new AppPopularSearchesView(popular.keywords());
    }
}
