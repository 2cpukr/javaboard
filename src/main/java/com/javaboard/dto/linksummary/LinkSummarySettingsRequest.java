package com.javaboard.dto.linksummary;

/**
 * @param model      which AI model writes them; {@code null} leaves it as it is
 * @param detail     whether links to pages in another language open for more in Korean
 * @param excluded   sites left out, one a line
 * @param retryTimes when a site that did not answer is tried again, "10분, 1시간"
 * @param todayPage  the page "오늘의 링크"; {@code null} leaves it as it is, as with its boxes on the home page and in the sidebar
 */
public record LinkSummarySettingsRequest(boolean enabled, String model, boolean detail, String dailyLimit, String excluded, String retryTimes,
                                         Boolean todayPage, Boolean todayHome, Boolean todaySidebar) {
}
