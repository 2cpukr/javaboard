package com.javaboard.service.linksummary;

import java.util.Optional;

/**
 * What a link leads to, as the AI is asked about it.
 *
 * @param more   the longer text told in Korean when the summary is opened; only of a page in another language
 * @param source what the page says it is from; "" when it does not say
 * @param headline the title it is shown under when there is too little text for the AI ({@link PageHeadline}); "" for none
 */
record LinkPage(PageText text, Optional<PageText> more, String source, String headline) {

    static LinkPage of(String host, String html) {
        var text = PageText.of(html);
        return new LinkPage(text, text.foreign() ? Optional.of(PageText.of(html, PageText.MAX_DETAIL_TEXT)) : Optional.empty(),
                PageSource.of(host, html), PageHeadline.of(html));
    }

    /** What is shown of a page that the AI is not asked about; empty when it does not say its title. */
    Optional<WrittenSummary> unasked() {
        return WrittenSummary.titled(source, headline);
    }
}
