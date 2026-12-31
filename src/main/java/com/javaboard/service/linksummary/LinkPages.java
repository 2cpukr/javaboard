package com.javaboard.service.linksummary;

import org.springframework.stereotype.Component;

import java.net.URI;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

/** What a link leads to: a web page to be summarised, or somebody's post on a {@link PostSite}. */
@Component
class LinkPages {

    private final PageReader pages;
    private final List<PostSite> sites;

    LinkPages(PageReader pages, List<PostSite> sites) {
        this.pages = pages;
        this.sites = sites;
    }

    /** Whether only the author of what is behind this link is told ({@link #author}). */
    boolean posts(URI address) {
        return sites.stream().anyMatch(site -> site.has(address.getHost()));
    }

    /**
     * Whose post it is; empty when that cannot be told.
     *
     * @param refused hosts not to be read
     * @throws PageReader.NoAnswer when the site is down, too slow or too busy
     */
    Optional<String> author(URI address, Predicate<String> refused) {
        return refused.test(address.getHost()) ? Optional.empty() : sites.stream().filter(site -> site.has(address.getHost())).findFirst()
                .flatMap(site -> site.author(address, question -> pages.readJson(question, refused)));
    }

    /** A web page; empty when there is nothing to summarise. As {@link #author} otherwise. */
    Optional<LinkPage> read(URI address, Predicate<String> refused) {
        return pages.read(address, refused).map(html -> LinkPage.of(address.getHost(), html)).filter(page -> page.text().readable());
    }
}
