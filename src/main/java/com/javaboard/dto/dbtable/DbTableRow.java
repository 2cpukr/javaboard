package com.javaboard.dto.dbtable;

/**
 * A table on the DB table screens, its partitions counted with it.
 *
 * @param description what it holds, or an empty text for a table nobody described
 * @param partitions  "월별 13개", "게시판별 12개", or {@code null} for a table without partitions
 * @param rowEstimate the planner's estimate, or {@code null} while the database has not counted the table yet
 */
public record DbTableRow(String name, String description, String partitions, Long rowEstimate, String dataSize,
                         String indexSize, String totalSize) {
}
