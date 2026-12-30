package com.javaboard.dto.linksummary;

/** What one AI is told: for the summary, and for "한국어로 자세히 보기". */
public record LinkSummaryPromptRequest(String prompt, String detail) {
}
