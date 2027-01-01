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
 * The boxes of "오늘의 링크" ({@link TodayLinks}) on other pages (fragments/today-links, {@code @todayLinkBoxes}): on the home page where it is
 * placed ({@link HomeLayout}), and in the sidebar of the pages that do not show the links already. A phone has neither: its row of board names leads to the page.
 */
@Component("todayLinkBoxes")
public class TodayLinkBoxes {

    private final TodayLinks links;
    private final TodayLinkSettings settings;
    private final LinkSummarySettings summaries;
    private final HomeLayout layout;
    private final PhoneRequest phones;

    public TodayLinkBoxes(TodayLinks links, TodayLinkSettings settings, LinkSummarySettings summaries, HomeLayout layout, PhoneRequest phones) {
        this.links = links;
        this.settings = settings;
        this.summaries = summaries;
        this.layout = layout;
        this.phones = phones;
    }

    /** The home page's box. Without links it is there and says so (user decision 2027-01-01). */
    public List<Item> onHome() {
        return links.box(viewer());
    }

    /** The sidebar's box; {@code null}: there is none. {@code home}: on the home page, which may have a box of its own. */
    public List<Item> inSidebar(boolean home) {
        return settings.sidebar() && !phones.phone() && !(home && layout.showsLinks()) && !onPage(path()) ? links.box(viewer()) : null;
    }

    /** Whether the page is there, for "더보기" and a phone's row of board names. */
    public boolean page() {
        return settings.page();
    }

    /** Whether the page's links tell the server that they are opened (site-ui/link-opens.js). */
    public boolean counted() {
        return summaries.enabled();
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
