package com.javaboard.dto.search;

import java.time.LocalDate;
import java.util.List;

/**
 * The search statistics screen: the period and board chosen, popular keywords (people per keyword), keywords whose
 * searches found nothing (searches per keyword) and the newest searches of the period (kept {@code retentionMonths} months).
 */
public record SearchStatsView(LocalDate from, LocalDate to, Long boardId, List<Board> boards, long searches,
                              List<Keyword> popular, long popularMax, List<Missing> withoutResults, List<Search> recent,
                              int retentionMonths) {

    /** A board to choose; {@code group} is its board group's name. */
    public record Board(Long id, String name, String group) {
    }

    public record Keyword(int rank, String keyword, long people) {
    }

    /** A keyword whose searches found no post, and how many such searches there were. */
    public record Missing(int rank, String keyword, long searches) {
    }

    /** {@code results}: posts found, {@code null} for searches recorded before results were counted. */
    public record Search(String time, String board, String field, String keyword, boolean member, Integer results) {
    }
}
