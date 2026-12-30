package com.javaboard.dto.board;

import java.util.List;

/**
 * What "한국어로 자세히 보기" under a link opens.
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
