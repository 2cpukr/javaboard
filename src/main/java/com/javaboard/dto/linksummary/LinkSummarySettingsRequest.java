package com.javaboard.dto.linksummary;

/** @param excluded sites left out, one a line */
public record LinkSummarySettingsRequest(boolean enabled, String dailyLimit, String excluded) {
}
