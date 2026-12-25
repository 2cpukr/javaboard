package com.javaboard.dto.dbtable;

import java.util.List;

/**
 * The DB table list: the totals of the whole database, and the tables that match the search, the largest first.
 *
 * @param available whether this database can be shown (PostgreSQL only)
 */
public record DbTableListView(boolean available, String query, String databaseSize, int tableCount, String indexSize,
                              List<DbTableRow> tables) {
}
