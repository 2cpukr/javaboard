package com.javaboard.support;

import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestContextManager;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** A test class that leaves a site setting changed fails, however it changed it; one that puts it back does not. */
class SettingsLeakCheckTest extends WebIntegrationTest {

    private static final String KEY = "footer.text";

    @Test
    void aChangedNewOrMissingSettingIsNamed() {
        var before = new HashMap<>(Map.of("same", "1", "changed", "1", "gone", "1"));
        before.put("empty", null);
        var after = new HashMap<>(Map.of("same", "1", "changed", "2", "added", "1"));
        after.put("empty", null);
        assertThat(SettingsLeakCheck.changed(before, after)).containsExactly("added", "changed", "gone");
        assertThat(SettingsLeakCheck.changed(before, before)).isEmpty();
    }

    @Test
    void everyTestClassIsWatchedAndTheOneThatLeavesASettingIsTold() throws Exception {
        var manager = new TestContextManager(getClass());
        var check = manager.getTestExecutionListeners().stream().filter(SettingsLeakCheck.class::isInstance).findFirst()
                .map(SettingsLeakCheck.class::cast).orElseThrow();
        var context = manager.getTestContext();

        check.beforeTestClass(context);
        siteSettings().set(KEY, "leak-check-value");
        assertThatThrownBy(() -> check.afterTestClass(context)).isInstanceOf(AssertionError.class)
                .hasMessageContaining("SettingsLeakCheckTest").hasMessageContaining(KEY).hasMessageNotContaining("leak-check-value");

        siteSettings().restore();
        check.beforeTestClass(context);
        siteSettings().keep(KEY);
        jdbcTemplate.update("UPDATE site_" + "settings SET setting_value = 'saved on a screen' WHERE setting_key = ?", KEY);
        siteSettings().restore();
        assertThatCode(() -> check.afterTestClass(context)).doesNotThrowAnyException();
    }
}
