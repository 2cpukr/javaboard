package com.javaboard.dto.linksummary;

/**
 * What one AI made of a tried link.
 *
 * @param ai      its id
 * @param seconds how long it took, e.g. {@code 1.2}; {@code null} when it was not asked
 * @param failure why there is no summary; {@code null} when there is
 */
public record LinkSummaryTry(String ai, String seconds, String source, String title, String summary, String failure) {
}
