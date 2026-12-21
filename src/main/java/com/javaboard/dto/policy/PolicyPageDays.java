package com.javaboard.dto.policy;

/**
 * The days a public policy page shows ({@code yyyy-MM-dd}): {@code effective} when the official text took effect (null
 * for text written before versions were kept: the page then shows when it was saved), {@code upcoming} when a scheduled
 * version will (null when none is).
 */
public record PolicyPageDays(String effective, String upcoming) {
}
