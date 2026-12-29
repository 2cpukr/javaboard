package com.javaboard.service.editor.parts;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

import java.util.ArrayList;
import java.util.List;

/**
 * A table's rows with cells that may take several places ({@code colspan}, {@code rowspan}). Every cell is kept within
 * the table and off the places of others, so a document cannot ask a browser for a table larger than allowed.
 */
final class TableGrid {

    static final String COLUMNS = "colspan";
    static final String ROWS = "rowspan";

    private TableGrid() {
    }

    /** Copies how many places a cell takes, where it is more than one. */
    static ObjectNode spans(JsonNode attrs, ObjectNode out) {
        put(out, COLUMNS, span(attrs, COLUMNS));
        put(out, ROWS, span(attrs, ROWS));
        return out;
    }

    /** The value for the HTML, null for a single place. */
    static String written(JsonNode attrs, String name) {
        int span = span(attrs, name);
        return span > 1 ? String.valueOf(span) : null;
    }

    /** The rows with what lies outside of {@code maxRows} by {@code maxColumns} left out, and no row without a cell. */
    static List<ObjectNode> within(List<ObjectNode> given, int maxRows, int maxColumns) {
        var rows = given.subList(0, Math.min(given.size(), maxRows));
        // Whose cell lies on each place.
        var places = new ObjectNode[rows.size()][maxColumns];
        var kept = new ArrayList<ObjectNode>();
        for (int row = 0; row < rows.size(); row++) {
            var cells = JsonNodeFactory.instance.arrayNode();
            int column = 0;
            for (var each : rows.get(row).path("content")) {
                while (column < maxColumns && places[row][column] != null) {
                    column++;
                }
                if (column == maxColumns) {
                    break;
                }
                var cell = (ObjectNode) each;
                int columns = 1;
                while (columns < span(cell.get("attrs"), COLUMNS) && column + columns < maxColumns
                        && places[row][column + columns] == null) {
                    columns++;
                }
                int down = Math.min(span(cell.get("attrs"), ROWS), rows.size() - row);
                setSpans(cell, columns, down);
                for (int below = row; below < row + down; below++) {
                    for (int beside = column; beside < column + columns; beside++) {
                        places[below][beside] = cell;
                    }
                }
                cells.add(cell);
                column += columns;
            }
            if (cells.isEmpty()) {
                shorten(places[row]);
            } else {
                rows.get(row).set("content", cells);
                kept.add(rows.get(row));
            }
        }
        return kept;
    }

    /** The cells from above lose the row, which has none of its own. */
    private static void shorten(ObjectNode[] places) {
        ObjectNode last = null;
        for (var cell : places) {
            if (cell != null && cell != last) {
                setSpans(cell, span(cell.get("attrs"), COLUMNS), span(cell.get("attrs"), ROWS) - 1);
            }
            last = cell;
        }
    }

    private static void setSpans(ObjectNode cell, int columns, int rows) {
        var attrs = JsonNodeFactory.instance.objectNode();
        put(attrs, COLUMNS, columns);
        put(attrs, ROWS, rows);
        if (attrs.isEmpty()) {
            cell.remove("attrs");
        } else {
            cell.set("attrs", attrs);
        }
    }

    private static void put(ObjectNode attrs, String name, int span) {
        if (span > 1) {
            attrs.put(name, span);
        }
    }

    private static int span(JsonNode attrs, String name) {
        var value = attrs == null ? null : attrs.get(name);
        return value != null && value.isInt() ? Math.max(value.asInt(), 1) : 1;
    }
}
