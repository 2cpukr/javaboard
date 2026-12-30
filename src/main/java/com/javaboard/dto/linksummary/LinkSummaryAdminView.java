package com.javaboard.dto.linksummary;

import com.javaboard.dto.ai.AiPromptView;

import java.util.List;

/** The admin screen 링크 요약. */
public record LinkSummaryAdminView(boolean enabled, int dailyLimit, String excluded, String retryTimes, List<AiPromptView> prompts) {
}
