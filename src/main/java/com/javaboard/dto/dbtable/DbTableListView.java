package com.javaboard.dto.dbtable;

import java.util.List;

/**
 * The DB table list: the totals of the whole database, and the tables that match the search, in the order asked for.
 *
 * @param available whether this database can be shown (PostgreSQL only)
 * @param sort      the column the tables are sorted by, going up when {@code ascending}
 */
public record DbTableListView(boolean available, String query, DbTableSort sort, boolean ascending, String databaseSize, int tableCount, String indexSize,
                              List<DbTableRow> tables) {

    /** The direction a click on the column asks for: the other one of the column in use, else its own first one. */
    public String nextDirection(DbTableSort column) {
        return (column == sort ? !ascending : column.ascending(null)) ? "asc" : "desc";
    }
}
