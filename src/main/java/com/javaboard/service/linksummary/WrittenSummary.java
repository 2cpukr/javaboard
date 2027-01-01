package com.javaboard.service.linksummary;

import com.javaboard.domain.link.LinkSummary;
import com.javaboard.dto.common.HiddenCharacters;
import tools.jackson.databind.JsonNode;

import java.util.Optional;

/**
 * An AI's summary of a page as it is shown: plain text, cut to its room.
 *
 * @param source  the paper's or site's name; {@code null} when not known
 * @param summary {@code null} for a page the prompt says not to summarise (politics...) or with too little text: its source and title are shown alone
 */
record WrittenSummary(String source, String title, String summary) {

    /** The longest answer paid for. */
    static final int MAX_ANSWER_TOKENS = 800;

    /** Somebody's post ({@link PostSite}): whose it is and nothing else. */
    static WrittenSummary author(String author) {
        return new WrittenSummary(shown(author, LinkSummary.MAX_SOURCE).orElse(null), null, null);
    }

    /** A page with too little text to ask about: what it says of itself. Empty without a title. */
    static Optional<WrittenSummary> titled(String source, String title) {
        return shown(title, LinkSummary.MAX_TITLE).map(shown -> new WrittenSummary(shown(source, LinkSummary.MAX_SOURCE).orElse(null), shown, null));
    }

    /** What an AI is asked about a page: its own words only, no address, nothing of the post. */
    static String question(PageText page) {
        return "제목: " + page.title() + "\n\n본문:\n" + page.text();
    }

    /**
     * Empty when the AI could make nothing of the page, or did not answer as told.
     *
     * @param source what the page says it is from, which goes before the AI's guess; "" when it does not say
     */
    static Optional<WrittenSummary> of(JsonNode answer, String source) {
        var title = text(answer, "title", LinkSummary.MAX_TITLE);
        var summary = text(answer, "summary", LinkSummary.MAX_SUMMARY);
        boolean skipped = answer.path("skip").asBoolean(false);
        return title.isPresent() && (skipped || answer.path("readable").asBoolean(true) && summary.isPresent())
                ? Optional.of(new WrittenSummary(shown(source, LinkSummary.MAX_SOURCE)
                        .or(() -> text(answer, "source", LinkSummary.MAX_SOURCE)).orElse(null), title.get(), skipped ? null : summary.get()))
                : Optional.empty();
    }

    private static Optional<String> text(JsonNode answer, String name, int max) {
        return shown(answer.path(name).asString(""), max);
    }

    private static Optional<String> shown(String text, int max) {
        return Optional.of(HiddenCharacters.shown(text.replaceAll("\\s+", " "), max)).filter(shown -> !shown.isEmpty());
    }
}
