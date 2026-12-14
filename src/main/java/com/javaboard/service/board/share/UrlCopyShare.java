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

    @Override
    public int order() {
        return 100;
    }
}
