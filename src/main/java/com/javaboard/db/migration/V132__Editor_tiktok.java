package com.javaboard.db.migration;

import com.javaboard.service.editor.EditorFeatures;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.stereotype.Component;

/**
 * Switches on the web editor's TikTok videos for a site that already saved its allowed features
 * ({@code editor.features}), as a new site gets them. Only once: an administrator who switches them off keeps them off.
 */
@Component
public class V132__Editor_tiktok extends BaseJavaMigration {

    @Override
    public void migrate(Context context) {
        var jdbc = new JdbcTemplate(new SingleConnectionDataSource(context.getConnection(), true));
        for (var saved : jdbc.queryForList("SELECT setting_value FROM site_settings WHERE setting_key = ?", String.class,
                EditorFeatures.KEY)) {
            jdbc.update("UPDATE site_settings SET setting_value = ? WHERE setting_key = ?", migrated(saved),
                    EditorFeatures.KEY);
        }
    }

    static String migrated(String saved) {
        var lines = saved == null ? "" : saved.strip();
        if (lines.lines().map(String::strip).anyMatch("tiktok"::equals)) {
            return lines;
        }
        return lines.isEmpty() ? "tiktok" : lines + "\ntiktok";
    }
}
