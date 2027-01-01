package com.javaboard.dto.adcheck;

public record AdCheckSettingsRequest(String model, Boolean comments, Boolean photos, String dailyLimit, String reportScore, String secretScore,
                                     String skipDays, String skipPosts, Pause pause) {

    /** Hours and days ({@link AdPauseView}). */
    public record Pause(Boolean on, String first, String second, String third, String days) {
    }
}
