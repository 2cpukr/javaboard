package com.javaboard.service.linksummary;

import com.javaboard.domain.link.LinkDetail;
import com.javaboard.dto.common.HiddenCharacters;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;

/** An AI's lines about a foreign page as they are shown: plain text, cut to their room. */
final class WrittenDetail {

    /** The longest answer paid for. */
    static final int MAX_ANSWER_TOKENS = 3000;
    private static final int MAX_LINE = 400;

    private WrittenDetail() {
    }

    /** Empty when the AI could make nothing of the page, or did not answer as told. */
    static List<String> of(JsonNode answer) {
        var lines = new ArrayList<String>();
        if (!answer.path("readable").asBoolean(true)) {
            return lines;
        }
        int room = LinkDetail.MAX_DETAIL;
        for (var written : written(answer.path("lines"))) {
            var line = HiddenCharacters.shown(written.replaceAll("\\s+", " ").replaceFirst("^ ?[-*•·] ", ""), MAX_LINE);
            if (line.isEmpty()) {
                continue;
            }
            room -= line.length() + 1;
            if (room < 0) {
                break;
            }
            lines.add(line);
        }
        return lines;
    }

    /** Some write one text instead of a list. */
    private static List<String> written(JsonNode lines) {
        return lines.isArray() ? lines.valueStream().map(line -> line.asString("")).toList() : lines.asString("").lines().toList();
    }
}
