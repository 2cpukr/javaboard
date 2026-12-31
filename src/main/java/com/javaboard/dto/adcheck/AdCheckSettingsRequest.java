package com.javaboard.dto.adcheck;

public record AdCheckSettingsRequest(String model, String dailyLimit, String reportScore, String secretScore) {
}
