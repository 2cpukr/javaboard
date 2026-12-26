package com.javaboard.db.migration;

import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.stereotype.Component;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * The home page is laid out by one site setting, {@code home.rows}; the two columns' settings {@code home.left} and
 * {@code home.right} are gone. A site that placed boxes there and wrote no rows gets the same columns as rows. Left
 * alone, the old rows would stay in the table with nothing reading them.
 */
@Component
public class V144__Home_rows_only extends BaseJavaMigration {

    private static final String ROWS = "home.rows";

    @Override
    public void migrate(Context context) {
        var jdbc = new JdbcTemplate(new SingleConnectionDataSource(context.getConnection(), true));
        var columns = rows(value(jdbc, "home.left"), value(jdbc, "home.right"));
        if (!columns.isEmpty() && value(jdbc, ROWS).isBlank()) {
            var now = Timestamp.from(Instant.now());
            if (jdbc.update("UPDATE site_settings SET setting_value = ?, updated_at = ? WHERE setting_key = ?", columns, now, ROWS) == 0) {
                // A site from before home.rows: its row takes the group and place of the columns' settings.
                var column = jdbc.queryForList("SELECT group_id, sort_order FROM site_settings "
                        + "WHERE setting_key IN ('home.left', 'home.right') ORDER BY setting_key").getFirst();
                jdbc.update("INSERT INTO site_settings (setting_key, setting_value, value_type, group_id, sort_order, updated_at) "
                        + "VALUES (?, ?, 'STRING', ?, ?, ?)", ROWS, columns, column.get("group_id"), column.get("sort_order"), now);
            }
        }
        jdbc.update("DELETE FROM site_settings WHERE setting_key IN ('home.left', 'home.right')");
    }

    private static String value(JdbcTemplate jdbc, String key) {
        return jdbc.queryForList("SELECT setting_value FROM site_settings WHERE setting_key = ?", String.class, key)
                .stream().findFirst().orElse("");
    }

    /** The two columns side by side: half rows under each other share their columns, so the boxes stack as before. */
    static String rows(String left, String right) {
        var lefts = lines(left);
        var rights = lines(right);
        var rows = new ArrayList<String>();
        for (int at = 0; at < Math.max(lefts.size(), rights.size()); at++) {
            rows.add((line(lefts, at) + " | " + line(rights, at)).strip());
        }
        return String.join("\n", rows);
    }

    private static List<String> lines(String value) {
        return value.lines().map(String::strip).filter(line -> !line.isEmpty()).toList();
    }

    private static String line(List<String> lines, int at) {
        return at < lines.size() ? lines.get(at) : "";
    }
}
