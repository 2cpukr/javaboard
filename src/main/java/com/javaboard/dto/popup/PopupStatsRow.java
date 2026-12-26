package com.javaboard.dto.popup;

/**
 * Impressions, link clicks and "다시 보지 않기" presses of one popup (or all of them), with clicks and hides per 100
 * impressions ("0.00"); {@code deletedOn} is the day a deleted popup was deleted, else null.
 */
public record PopupStatsRow(Long popupId, String label, String typeLabel, String deletedOn, long impressions, long clicks,
                            long hides, String clickRate, String hideRate) {
}
