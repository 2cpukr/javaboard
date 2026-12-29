package com.javaboard.dto.linksummary;

/**
 * @param excluded   sites left out, one a line
 * @param retryTimes when a site that did not answer is tried again, "10분, 1시간"
 */
public record LinkSummarySettingsRequest(boolean enabled, String dailyLimit, String excluded, String retryTimes) {
}
