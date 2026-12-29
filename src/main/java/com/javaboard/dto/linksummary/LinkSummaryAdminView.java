package com.javaboard.dto.linksummary;

import java.util.List;

/** The admin screen 링크 요약. */
public record LinkSummaryAdminView(boolean enabled, int dailyLimit, String excluded, String retryTimes, List<Prompt> prompts) {

    /** @param first the prompt it starts with, for going back to it */
    public record Prompt(String ai, String name, boolean hasKey, String prompt, String first) {
    }
}
