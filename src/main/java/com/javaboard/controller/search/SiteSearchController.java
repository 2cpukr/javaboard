package com.javaboard.controller.search;

import com.javaboard.security.SitePublicPages;
import java.util.List;
import com.javaboard.controller.site.SitePage;
import com.javaboard.dto.search.SiteSearch;
import com.javaboard.dto.search.SiteSearchView;
import com.javaboard.exception.SearchBusyException;
import com.javaboard.service.search.PopularSearches;
import com.javaboard.service.search.SearchQueries;
import com.javaboard.service.search.SiteSearchService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** Site search ({@code /search}, the header search box), open to everyone; results only from readable boards. */
@SitePage
public class SiteSearchController implements SitePublicPages {

    private final SiteSearchService search;
    private final SearchQueries searchQueries;
    private final PopularSearches popular;

    public SiteSearchController(SiteSearchService search, SearchQueries searchQueries, PopularSearches popular) {
        this.search = search;
        this.searchQueries = searchQueries;
        this.popular = popular;
    }

    @GetMapping(value = "/search", produces = MediaType.TEXT_HTML_VALUE)
    public String search(@RequestParam(required = false) String q, @RequestParam(required = false) Long board,
                         @RequestParam(required = false) SiteSearch.Sort sort, @RequestParam(defaultValue = "1") int page,
                         Authentication authentication, HttpServletRequest request, HttpServletResponse response, Model model) {
        var checked = searchQueries.site(q, board, sort);
        model.addAttribute("popularSearches", popular.keywords());
        SiteSearchView result;
        try {
            result = search.search(authentication, checked.search(), page);
        } catch (SearchBusyException busy) {
            response.setStatus(busy.getStatus().value());
            model.addAttribute("searchRefusal", busy.getMessage());
            model.addAttribute("result", SiteSearchView.empty(checked.search()));
            return "search/results";
        }
        model.addAttribute("searchRefusal", checked.refusal());
        // As on a board (BoardListModel): what was typed stays in the box.
        model.addAttribute("searchTyped", checked.refusal() == null ? null : q);
        model.addAttribute("result", result);
        searchQueries.recordSite(checked.search(), page, result.total(), request, authentication);
        return "search/results";
    }

    /** Site search: everyone; results come only from boards the visitor may read (SiteSearchService). */
    @Override
    public List<String> paths() {
        return List.of("/search");
    }
}
