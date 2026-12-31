package com.javaboard.dto.point;

/**
 * What writing a post takes, as the line beside the 글쓰기 button says it: {@code before}, {@code what} in bold, {@code after}.
 *
 * @param linkName a link after the line, {@code null} for none (the web only)
 * @param linkPath where it goes, an address of this site
 */
public record WriteCost(String before, String what, String after, String linkName, String linkPath) {

    /** The line without its link. */
    public String text() {
        return before + what + after;
    }
}
