package com.javaboard.dto.common;

import java.time.LocalDate;

/**
 * What was counted of one banner or popup on a day, or on all the days shown ({@code day} null): the browsers that saw it,
 * those that pressed its link, those per 100 that saw it ("0.00"), and of a popup those that pressed "다시 보지 않기".
 */
public record ItemDayStats(LocalDate day, long impressions, long clicks, String clickRate, long hides) {
}
