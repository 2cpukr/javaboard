package com.javaboard.service.linksummary;

import com.javaboard.domain.link.LinkSummary;
import com.javaboard.dto.common.HiddenCharacters;
import tools.jackson.databind.JsonNode;

import java.util.Optional;

/**
 * An AI's summary of a page as it is shown: plain text, cut to its room.
 *
 * @param source the paper's or site's name; {@code null} when not known
 */
record WrittenSummary(String source, String title, String summary) {

    /** The longest answer paid for. */
    static final int MAX_ANSWER_TOKENS = 800;

    /** What an AI is asked about a page: its own words only, no address, nothing of the post. */
    static String question(PageText page) {
        return "제목: " + page.title() + "\n\n본문:\n" + page.text();
    }

    /** Empty when the AI could make nothing of the page, or did not answer as told. */
    static Optional<WrittenSummary> of(JsonNode answer) {
        var title = text(answer, "title", LinkSummary.MAX_TITLE);
        var summary = text(answer, "summary", LinkSummary.MAX_SUMMARY);
        return answer.path("readable").asBoolean(true) && title.isPresent() && summary.isPresent()
                ? Optional.of(new WrittenSummary(text(answer, "source", LinkSummary.MAX_SOURCE).orElse(null), title.get(), summary.get()))
                : Optional.empty();
    }

    private static Optional<String> text(JsonNode answer, String name, int max) {
        return Optional.of(HiddenCharacters.shown(answer.path(name).asString("").replaceAll("\\s+", " "), max))
                .filter(text -> !text.isEmpty());
    }
}
