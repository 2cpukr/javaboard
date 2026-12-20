package com.javaboard.db.migration;

import com.javaboard.service.editor.EditorFeatures;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Switches on the web editor's table, highlight, check list and fold for a site that already saved its allowed
 * features ({@code editor.features}), as a new site gets them (all features are allowed by default). Only once: an
 * administrator who switches one off later keeps it off. A Java migration so the lines are joined without
 * database-specific string functions.
 */
@Component
public class V94__Editor_table_and_extras extends BaseJavaMigration {

    static final List<String> ADDED = List.of("table", "highlight", "taskList", "details");

    @Override
    public void migrate(Context context) throws Exception {
        var connection = context.getConnection();
        String current;
        try (var query = connection.prepareStatement("SELECT setting_value FROM site_settings WHERE setting_key = ?")) {
            query.setString(1, EditorFeatures.KEY);
            try (var rows = query.executeQuery()) {
                if (!rows.next()) {
                    return;
                }
                current = rows.getString(1) == null ? "" : rows.getString(1);
            }
        }
        try (var update = connection.prepareStatement("UPDATE site_settings SET setting_value = ? WHERE setting_key = ?")) {
            update.setString(1, migrated(current));
            update.setString(2, EditorFeatures.KEY);
            update.executeUpdate();
        }
    }

    static String migrated(String current) {
        var lines = new ArrayList<>(current.lines().map(String::strip).filter(line -> !line.isEmpty()).toList());
        ADDED.stream().filter(key -> !lines.contains(key)).forEach(lines::add);
        return String.join("\n", lines);
    }
}
