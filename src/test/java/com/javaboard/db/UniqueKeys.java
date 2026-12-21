package com.javaboard.db;

import jakarta.persistence.Column;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/** The unique keys an entity declares, as {@code table[column, column]}, to compare with those of the migrations. */
final class UniqueKeys {

    private UniqueKeys() {
    }

    /** Adds the entity's table to {@code tables} and its unique keys (besides the primary key) to {@code keys}. */
    static void of(Class<?> entity, Set<String> tables, Set<String> keys) {
        var table = entity.getAnnotation(Table.class);
        var name = table == null || table.name().isEmpty() ? snake(entity.getSimpleName()) : table.name();
        tables.add(name);
        if (table != null) {
            for (var unique : table.uniqueConstraints()) {
                keys.add(name + new TreeSet<>(List.of(unique.columnNames())));
            }
            Arrays.stream(table.indexes()).filter(index -> index.unique()).forEach(index -> keys.add(name
                    + new TreeSet<>(Arrays.stream(index.columnList().split(",")).map(each -> each.strip().split(" ")[0]).toList())));
        }
        for (Class<?> type = entity; type != null && type != Object.class; type = type.getSuperclass()) {
            for (var field : type.getDeclaredFields()) {
                var column = field.getAnnotation(Column.class);
                var join = field.getAnnotation(JoinColumn.class);
                if (column != null && column.unique()) {
                    keys.add(name + "[" + (column.name().isEmpty() ? snake(field.getName()) : column.name()) + "]");
                }
                if (join != null && join.unique()) {
                    keys.add(name + "[" + join.name() + "]");
                }
            }
        }
    }

    private static String snake(String name) {
        return name.replaceAll("([a-z0-9])([A-Z])", "$1_$2").toLowerCase(java.util.Locale.ROOT);
    }
}
