package com.javaboard.service.board.sitemap;

import java.util.List;

/** Pages of a feature that visitors may open and search engines should know of; a bean of this type adds them to {@link Sitemap#boards}. */
public interface SitemapPages {

    /** Their paths, of plain address characters, starting with {@code /}. */
    List<String> paths();
}
