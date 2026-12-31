package com.javaboard.dto.adcheck;

public record AdCheckSettingsRequest(Boolean comments, Boolean photos, String dailyLimit, String reportScore, String secretScore) {
}
