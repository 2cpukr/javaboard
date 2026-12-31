package com.javaboard.dto.linksummary;

import com.javaboard.dto.ai.AiTryModel;

import java.util.List;

/**
 * What one model made of a tried link.
 *
 * @param lines   what "한국어로 자세히 보기" would open; empty for a page in Korean
 * @param failure why there is no summary; {@code null} when there is
 */
public record LinkSummaryTry(AiTryModel by, String source, String title, String summary, List<String> lines, String failure) {
}
