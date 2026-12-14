package com.javaboard.service.footer;

import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;

/** The site footer's links from every {@link FooterLinkSource}, in order; templates use it as {@code @siteFooter}. */
@Component("siteFooter")
public class SiteFooter {

    private final List<FooterLinkSource> sources;

    public SiteFooter(List<FooterLinkSource> sources) {
        this.sources = sources;
    }

    public List<FooterLink> links() {
        return sources.stream().flatMap(source -> source.footerLinks().stream())
                .sorted(Comparator.comparingInt(FooterLink::order)).toList();
    }
}
