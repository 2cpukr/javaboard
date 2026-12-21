package com.javaboard.db.migration;

import com.javaboard.service.footer.FooterExtras;
import com.javaboard.service.policy.PolicyDocuments;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;
import org.springframework.stereotype.Component;

import java.util.ArrayList;

/**
 * The footer's policy links (terms, privacy policy) used to be fixed in code; now they are lines of the administrator's
 * {@code footer.links} so they can be edited, reordered and broken into rows. A site that already has that setting
 * gets the policy links put in front of its own links (the e-mail harvesting refusal too, unless it already links one),
 * so its footer looks the same. A new site is seeded with {@link FooterExtras#DEFAULT_LINKS} at start. A Java migration
 * so the text is joined without database-specific string functions.
 */
@Component
public class V66__Footer_policy_links extends BaseJavaMigration {

    @Override
    public void migrate(Context context) throws Exception {
        var connection = context.getConnection();
        String current;
        try (var query = connection.prepareStatement("SELECT setting_value FROM site_settings WHERE setting_key = ?")) {
            query.setString(1, FooterExtras.LINKS);
            try (var rows = query.executeQuery()) {
                if (!rows.next()) {
                    return;
                }
                current = rows.getString(1) == null ? "" : rows.getString(1).strip();
            }
        }
        try (var update = connection.prepareStatement("UPDATE site_settings SET setting_value = ? WHERE setting_key = ?")) {
            update.setString(1, migrated(current));
            update.setString(2, FooterExtras.LINKS);
            update.executeUpdate();
        }
    }

    static String migrated(String current) {
        var lines = new ArrayList<>(FooterExtras.DEFAULT_LINKS.lines().toList());
        if (current.contains("무단수집")) {
            lines.removeIf(line -> line.contains("/" + PolicyDocuments.EMAIL_REFUSAL));
        }
        if (!current.isEmpty()) {
            lines.add(current);
        }
        return String.join("\n", lines);
    }
}
