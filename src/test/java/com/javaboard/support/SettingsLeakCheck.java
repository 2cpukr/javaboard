package com.javaboard.support;

import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestContext;
import org.springframework.test.context.support.AbstractTestExecutionListener;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;

/**
 * Fails a test class that leaves a site setting other than it found it: classes with the same configuration share the
 * database, so the next one would run with it (points switched off, 37 classes; review 2026-12-28 R01). Every test class
 * with the application's database is watched ({@code META-INF/spring.factories}), once its {@code @AfterAll} methods and
 * the restore of {@link WebIntegrationTest#siteSettings()} have run. Names the settings only, not what they hold.
 */
class SettingsLeakCheck extends AbstractTestExecutionListener {

    private static final String BEFORE = SettingsLeakCheck.class.getName() + ".before";

    /** After Spring's own listeners before a class, so ahead of them after it, while the context is still open. */
    @Override
    public int getOrder() {
        return 100_000;
    }

    @Override
    public void beforeTestClass(TestContext context) {
        context.setAttribute(BEFORE, stored(context));
    }

    @Override
    @SuppressWarnings("unchecked")
    public void afterTestClass(TestContext context) {
        var before = (Map<String, String>) context.removeAttribute(BEFORE);
        if (before == null) {
            return;
        }
        Map<String, String> after;
        try {
            after = stored(context);
        } catch (BadSqlGrammarException dropped) {
            return; // the class had a database of its own and dropped it (db/PostgresTestSchema): nothing is left to share
        }
        var left = changed(before, after);
        if (!left.isEmpty()) {
            throw new AssertionError(context.getTestClass().getSimpleName() + " leaves site settings changed for the next test "
                    + "class: " + left + ". Change them with siteSettings().set(key, value), or call siteSettings().keep(key) "
                    + "before an admin screen saves them; both are put back after the class.");
        }
    }

    /** The keys added, taken away or holding another value. */
    static List<String> changed(Map<String, String> before, Map<String, String> after) {
        var keys = new TreeSet<>(before.keySet());
        keys.addAll(after.keySet());
        return keys.stream().filter(key -> before.containsKey(key) != after.containsKey(key)
                || !Objects.equals(before.get(key), after.get(key))).toList();
    }

    /** The settings now; {@code null} for a test without the application's database. */
    private static Map<String, String> stored(TestContext context) {
        var jdbc = context.getApplicationContext().getBeanProvider(JdbcTemplate.class).getIfAvailable();
        if (jdbc == null) {
            return null;
        }
        var settings = new HashMap<String, String>();
        jdbc.query("SELECT setting_key, setting_value FROM site_settings",
                row -> { settings.put(row.getString(1), row.getString(2)); });
        return settings;
    }
}
