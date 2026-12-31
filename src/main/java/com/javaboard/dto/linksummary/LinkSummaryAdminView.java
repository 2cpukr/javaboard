package com.javaboard.dto.linksummary;

import com.javaboard.dto.ai.AiPromptView;

import java.util.List;

/** The admin screen AI 링크 요약; {@code detailPrompts} are for "한국어로 자세히 보기", the same AIs in the same order. */
public record LinkSummaryAdminView(boolean enabled, boolean detail, int dailyLimit, String excluded, String retryTimes,
                                   List<AiPromptView> prompts, List<AiPromptView> detailPrompts) {
}
