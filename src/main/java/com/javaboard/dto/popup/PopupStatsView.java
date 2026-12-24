package com.javaboard.dto.popup;

import java.time.LocalDate;
import java.util.List;

/**
 * The popup statistics page: totals per popup in the period, and when one popup is chosen, its days ({@code daily},
 * every day of the period, zeros included, newest first; {@code maxImpressions} scales the bars).
 */
public record PopupStatsView(String query, LocalDate from, LocalDate to, List<PopupStatsRow> popups, PopupStatsRow total,
                             Long selectedId, String selectedName, List<PopupStatsRow> daily, long maxImpressions) {
}
