package com.javaboard.service.linksummary;

import org.springframework.stereotype.Component;

import java.net.URI;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

/** Opens the page behind a link to be summarised: as its {@link PostSite} says, any other as a web page. */
@Component
class LinkPages {

    private final PageReader pages;
    private final List<PostSite> sites;

    LinkPages(PageReader pages, List<PostSite> sites) {
        this.pages = pages;
        this.sites = sites;
    }

    /**
     * Empty when there is nothing to summarise.
     *
     * @param refused hosts not to be read
     * @throws PageReader.NoAnswer when the site is down, too slow or too busy
     */
    Optional<LinkPage> read(URI address, Predicate<String> refused) {
        var site = sites.stream().filter(one -> one.has(address.getHost())).findFirst();
        if (site.isEmpty()) {
            return pages.read(address, refused).map(html -> LinkPage.of(address.getHost(), html)).filter(page -> page.text().readable());
        }
        return refused.test(address.getHost()) ? Optional.empty()
                : site.get().question(address).flatMap(question -> pages.readJson(question, refused)).flatMap(site.get()::page);
    }
}
