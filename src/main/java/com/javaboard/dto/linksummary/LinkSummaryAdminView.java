package com.javaboard.dto.linksummary;

import com.javaboard.dto.ai.AiPromptView;
import com.javaboard.service.settings.SiteSettingDefinition.Choice;

import java.util.List;

/** The admin screen AI 링크 요약; {@code detailPrompts} are for "한국어로 자세히 보기", the same AIs in the same order; {@code model} is one of {@code models}. */
public record LinkSummaryAdminView(boolean enabled, String model, List<Choice> models, boolean detail, int dailyLimit, String excluded, String retryTimes,
                                   boolean todayPage, boolean todayHome, boolean todaySidebar,
                                   List<AiPromptView> prompts, List<AiPromptView> detailPrompts) {
}
