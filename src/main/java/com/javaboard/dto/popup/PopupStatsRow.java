package com.javaboard.dto.popup;

/**
 * Impressions, link clicks and "다시 보지 않기" presses of one popup (or all of them), with clicks per 100
 * impressions ("0.00").
 */
public record PopupStatsRow(Long popupId, String label, String typeLabel, long impressions, long clicks, long hides,
                            String clickRate) {
}
