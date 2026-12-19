package com.javaboard.service.board.share;

import org.springframework.stereotype.Component;

/** Copies the post's address to the clipboard (site-ui/share.js handles it, no settings). */
@Component
public class UrlCopyShare implements ShareTarget {

    @Override
    public String key() {
        return "url";
    }

    @Override
    public String label() {
        return "URL 복사";
    }

    /** A small link icon on the post's information line (user request 2026-12-19, not a text button by 목록). */
    @Override
    public String icon() {
        return "fragments/share :: linkIcon";
    }

    @Override
    public int order() {
        return 100;
    }
}
