package com.javaboard.dto.common;

/** What was counted of one banner in one of its places on all the days shown ({@code key}: the place in addresses). */
public record ItemPlaceStats(String key, String label, ItemDayStats total) {
}
