package com.javaboard.dto.adcheck;

public record AdCheckSettingsRequest(String model, Boolean comments, Boolean photos, String dailyLimit, String reportScore, String secretScore) {
}
