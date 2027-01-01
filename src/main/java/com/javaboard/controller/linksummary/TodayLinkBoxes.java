package com.javaboard.controller.linksummary;

import com.javaboard.controller.site.PhoneRequest;
import com.javaboard.dto.linksummary.TodayLinksView;
import com.javaboard.dto.linksummary.TodayLinksView.Item;
import com.javaboard.service.board.home.HomeLayout;
import com.javaboard.service.linksummary.LinkSummarySettings;
import com.javaboard.service.linksummary.TodayLinkSettings;
import com.javaboard.service.linksummary.TodayLinks;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.List;

/**
 * The boxes of "오늘의 링크" ({@link TodayLinks}) on other pages (fragments/today-links, {@code @todayLinkBoxes}): on the home page under the newest
 * posts, and in the sidebar of the pages that do not show the links already. A phone has neither: its row of board names leads to the page.
 */
@Component("todayLinkBoxes")
public class TodayLinkBoxes {

    private final TodayLinks links;
    private final TodayLinkSettings settings;
    private final LinkSummarySettings summaries;
    private final PhoneRequest phones;

    public TodayLinkBoxes(TodayLinks links, TodayLinkSettings settings, LinkSummarySettings summaries, PhoneRequest phones) {
        this.links = links;
        this.settings = settings;
        this.summaries = summaries;
        this.phones = phones;
    }

    /** The home page's box; empty: there is none. */
    public List<Item> onHome() {
        return settings.home() && !phones.phone() ? links.box(viewer()) : List.of();
    }

    /** The sidebar's box; empty: there is none. {@code home}: on the home page, which has a box of its own. */
    public List<Item> inSidebar(boolean home) {
        return settings.sidebar() && !phones.phone() && !(home && settings.home()) && !onPage(path()) ? links.box(viewer()) : List.of();
    }

    /** Whether there is a page to lead to, and a new link on it. */
    public boolean leadsToPage() {
        return settings.page() && !links.box(viewer()).isEmpty();
    }

    /** Whether the page is there for "더보기". */
    public boolean page() {
        return settings.page();
    }

    /** Whether the page's links tell the server that they are opened (site-ui/link-opens.js). */
    public boolean counted() {
        return summaries.enabled();
    }

    /** After which of the placed home page's sections the box stands: that of the newest posts, else the last. */
    public int homePlace(List<HomeLayout.Section> placed) {
        for (int i = 0; i < placed.size(); i++) {
            if (placed.get(i).columns().stream().flatMap(List::stream).anyMatch(cell -> cell.recent() != null)) {
                return i;
            }
        }
        return placed.size() - 1;
    }

    /** Whether {@code path} is one of the page's own. */
    public static boolean onPage(String path) {
        return path.equals(TodayLinksView.PATH) || path.startsWith(TodayLinksView.PATH + "/");
    }

    private static String path() {
        return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes
                ? attributes.getRequest().getRequestURI().substring(attributes.getRequest().getContextPath().length()) : "";
    }

    private static Authentication viewer() {
        var viewer = SecurityContextHolder.getContext().getAuthentication();
        return viewer instanceof AnonymousAuthenticationToken ? null : viewer;
    }
}
