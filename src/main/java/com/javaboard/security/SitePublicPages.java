package com.javaboard.security;

import java.util.List;

/**
 * Pages that visitors may open without signing in ({@code GET} only): a feature's own page (site search, attendance,
 * mini games, policies; its controller implements this) or a site repository's page, e.g. the redirect of its old
 * board's addresses. The site chain asks members to sign in for any other address it
 * does not know; a bean of this type adds its path patterns ({@code /old/*}, {@code /bbs/board.php}) after the core's
 * own rules, so it cannot open a page the core keeps for members or administrators. Each pattern starts with {@code /}.
 */
public interface SitePublicPages {

    /** Path patterns (Spring {@code PathPattern}) opened to visitors for {@code GET}. */
    List<String> paths();
}
