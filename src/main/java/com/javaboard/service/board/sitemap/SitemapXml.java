package com.javaboard.service.board.sitemap;

import org.springframework.web.util.HtmlUtils;

import java.time.Instant;

/** Writes a sitemap or a sitemap index (sitemaps.org protocol 0.9). */
final class SitemapXml {

    private static final String NAMESPACE = " xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\">\n";

    private final StringBuilder xml;
    private final String root;
    private final String entry;
    private final String base;

    private SitemapXml(String root, String entry, String siteAddress, int entries) {
        this.root = root;
        this.entry = entry;
        this.base = HtmlUtils.htmlEscape(siteAddress, "UTF-8");
        this.xml = new StringBuilder(200 + entries * 120).append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<")
                .append(root).append(NAMESPACE);
    }

    static SitemapXml addresses(String siteAddress, int entries) {
        return new SitemapXml("urlset", "url", siteAddress, entries);
    }

    static SitemapXml index(String siteAddress, int entries) {
        return new SitemapXml("sitemapindex", "sitemap", siteAddress, entries);
    }

    /** Adds {@code path + end} on the site (both of plain address characters), last changed then ({@code null}: not told). */
    SitemapXml add(String path, Object end, Instant changed) {
        xml.append('<').append(entry).append("><loc>").append(base).append(path).append(end).append("</loc>");
        if (changed != null) {
            xml.append("<lastmod>").append(changed).append("</lastmod>");
        }
        xml.append("</").append(entry).append(">\n");
        return this;
    }

    @Override
    public String toString() {
        return xml + "</" + root + ">\n";
    }
}
