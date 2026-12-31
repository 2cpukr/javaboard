package com.javaboard.dto.board;

import java.util.List;

/**
 * What follows the opened summary of a link to a page in another language.
 *
 * @param lines   a sentence each; empty when there is nothing to show
 * @param problem why there is nothing; {@code null} when there is
 */
public record LinkDetailView(List<String> lines, String problem) {

    public static LinkDetailView of(List<String> lines) {
        return new LinkDetailView(lines, null);
    }

    public static LinkDetailView none(String problem) {
        return new LinkDetailView(List.of(), problem);
    }
}
