package com.javaboard.service.linksummary;

import java.util.Optional;

/**
 * What a link leads to, as the AI is asked about it.
 *
 * @param more   the longer text told in Korean when the summary is opened; only of a page in another language
 * @param source what the page says it is from; "" when it does not say
 */
record LinkPage(PageText text, Optional<PageText> more, String source) {

    static LinkPage of(String host, String html) {
        var text = PageText.of(html);
        return new LinkPage(text, text.foreign() ? Optional.of(PageText.of(html, PageText.MAX_DETAIL_TEXT)) : Optional.empty(),
                PageSource.of(host, html));
    }
}
