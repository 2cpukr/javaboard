package com.javaboard.controller.linksummary;

import com.javaboard.controller.site.AnalyticsPage;
import com.javaboard.controller.site.SitePage;
import com.javaboard.controller.visitor.MarkedVisits;
import com.javaboard.dto.linksummary.LinkSearch;
import com.javaboard.dto.linksummary.TodayLinksView;
import com.javaboard.exception.BusinessException;
import com.javaboard.exception.SearchBusyException;
import com.javaboard.security.DatabaseUserPrincipal;
import com.javaboard.security.SitePublicPages;
import com.javaboard.service.linksummary.LinkOpens;
import com.javaboard.service.linksummary.TodayLinkChoice;
import com.javaboard.service.linksummary.TodayLinkSettings;
import com.javaboard.service.linksummary.TodayLinks;
import com.javaboard.service.search.SearchQueries;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.List;

/**
 * "오늘의 링크" ({@link TodayLinks}), open to everyone: {@code /links} with its search ({@code ?q=}), "요약 있는 것만"
 * ({@code ?state=summary}, or as the member left it) and each day's own page
 * ({@code /links/2026-12-31}), which may be shared and found by search engines. Not there while it is turned off.
 */
@SitePage
@AnalyticsPage
public class TodayLinksController implements SitePublicPages {

    private static final String SCREEN = "links/today";

    private final TodayLinks links;
    private final TodayLinkSettings settings;
    private final SearchQueries searches;
    private final TodayLinkChoice choice;
    private final LinkOpens opens;
    private final MarkedVisits visits;

    public TodayLinksController(TodayLinks links, TodayLinkSettings settings, SearchQueries searches, TodayLinkChoice choice, LinkOpens opens, MarkedVisits visits) {
        this.links = links;
        this.settings = settings;
        this.searches = searches;
        this.choice = choice;
        this.opens = opens;
        this.visits = visits;
    }

    @GetMapping(value = TodayLinksView.PATH, produces = MediaType.TEXT_HTML_VALUE)
    public String all(@RequestParam(required = false) String q, @RequestParam(required = false) String state,
                      @RequestParam(defaultValue = "1") int page, @AuthenticationPrincipal DatabaseUserPrincipal member, Authentication viewer,
                      HttpServletResponse response, Model model) {
        requirePage();
        var checked = searches.words(q);
        var search = new LinkSearch(checked.search(), told(state, member));
        var refusal = checked.refusal();
        var shown = (TodayLinksView) null;
        if (search.active()) {
            try {
                shown = links.search(viewer, search, page);
            } catch (SearchBusyException busy) {
                response.setStatus(busy.getStatus().value());
                refusal = busy.getMessage();
            }
        }
        model.addAttribute("links", shown != null ? shown : links.page(viewer, search.told(), refusal == null ? page : 1));
        model.addAttribute("keepsCheck", member != null);
        model.addAttribute("searchRefusal", refusal);
        model.addAttribute("searchTyped", refusal == null ? null : q);
        return SCREEN;
    }

    @GetMapping(value = TodayLinksView.PATH + "/{day:\\d{4}-\\d{2}-\\d{2}}", produces = MediaType.TEXT_HTML_VALUE)
    public String day(@PathVariable String day, @RequestParam(required = false) String state, @RequestParam(defaultValue = "1") int page,
                      @AuthenticationPrincipal DatabaseUserPrincipal member, Authentication viewer, Model model) {
        requirePage();
        var found = links.day(viewer, date(day), told(state, member), page).orElseThrow(TodayLinksController::notFound);
        model.addAttribute("day", found);
        model.addAttribute("keepsCheck", member != null);
        model.addAttribute("links", found.links());
        return SCREEN;
    }

    /** A member presses "요약 있는 것만" over the links or a day's: kept for them, and back there. A visitor's is a link instead. */
    @PostMapping(TodayLinksView.PATH + "/choice")
    public String keep(@RequestParam(defaultValue = "false") boolean told, @RequestParam(required = false) String q,
                       @RequestParam(required = false) String day, @AuthenticationPrincipal DatabaseUserPrincipal member) {
        requirePage();
        if (member != null) {
            choice.keep(member.getUserId(), told);
        }
        return "redirect:" + TodayLinksView.PATH + (day == null ? new LinkSearch(q, false).link(1) : "/" + date(day));
    }

    private boolean told(String state, DatabaseUserPrincipal member) {
        return LinkSearch.TOLD.equals(state) || member != null && choice.of(member.getUserId());
    }

    /** The browser tells that a link was opened; an unknown one is not counted. */
    @PostMapping(LinkOpens.PATH)
    public ResponseEntity<Void> opened(@RequestParam("i") long link, HttpServletRequest request, HttpServletResponse response) {
        return visits.report(request, response, mark -> opens.opened(link, mark));
    }

    @Override
    public List<String> paths() {
        return List.of(TodayLinksView.PATH, TodayLinksView.PATH + "/*");
    }

    private void requirePage() {
        if (!settings.page()) {
            throw notFound();
        }
    }

    private static LocalDate date(String day) {
        try {
            return LocalDate.parse(day);
        } catch (DateTimeException e) {
            throw notFound();
        }
    }

    private static BusinessException notFound() {
        return new BusinessException(HttpStatus.NOT_FOUND, "이 날에는 올라온 링크가 없습니다.");
    }
}
