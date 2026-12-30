package com.javaboard.dto.linksummary;

import java.util.List;

/**
 * What one AI made of a tried link.
 *
 * @param ai      its id
 * @param seconds how long it took, e.g. {@code 1.2}; {@code null} when it was not asked
 * @param lines   what "한국어로 자세히 보기" would open; empty for a page in Korean
 * @param failure why there is no summary; {@code null} when there is
 */
public record LinkSummaryTry(String ai, String seconds, String source, String title, String summary, List<String> lines, String failure) {
}
