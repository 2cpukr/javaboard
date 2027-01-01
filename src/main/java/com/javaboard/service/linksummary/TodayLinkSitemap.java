package com.javaboard.service.linksummary;

import com.javaboard.dto.linksummary.TodayLinksView;
import com.javaboard.service.board.sitemap.SitemapPages;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.stream.Stream;

/** "오늘의 링크" is content of the site (user decision 2027-01-01): search engines are told of it and of each day's page. */
@Component
class TodayLinkSitemap implements SitemapPages {

    /** Enough links for years of days; the days before them are reached from day to day. */
    private static final int MOST = 20_000;

    private final TodayLinkSettings settings;
    private final TodayLinks links;

    TodayLinkSitemap(TodayLinkSettings settings, TodayLinks links) {
        this.settings = settings;
        this.links = links;
    }

    @Override
    public List<String> paths() {
        if (!settings.page()) {
            return List.of();
        }
        var days = links.daysWithLinks(MOST);
        return days.isEmpty() ? List.of() : Stream.concat(Stream.of(TodayLinksView.PATH), days.stream().map(day -> TodayLinksView.PATH + "/" + day)).toList();
    }
}
