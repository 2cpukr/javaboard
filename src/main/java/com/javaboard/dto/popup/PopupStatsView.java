package com.javaboard.dto.popup;

import java.time.LocalDate;
import java.util.List;

/** The popup statistics page: totals per popup in the period; {@code query} is part of a name, null when not given. */
public record PopupStatsView(String query, LocalDate from, LocalDate to, List<PopupStatsRow> popups, PopupStatsRow total) {
}
