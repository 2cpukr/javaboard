package com.javaboard.service.settings;

import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Every setting is declared once for the settings screen ({@link SiteSettingDefinition}: seeded default, check) and
 * read through {@link SettingCache} with a fallback for a missing value. The two must agree: a setting nobody has saved
 * yet reads as its declared default.
 */
class SettingDefaultsTest extends WebIntegrationTest {

    @Autowired
    private List<SiteSettingDefinitions> owners;

    @Autowired
    private SettingCache cache;

    @Test
    void aMissingSettingReadsAsItsDeclaredDefault() {
        var mismatches = new ArrayList<String>();
        int compared = 0;
        for (var owner : owners) {
            for (var definition : owner.siteSettings()) {
                if (definition.isSecret()) {
                    continue;
                }
                for (var setting : cache.settings(definition.key())) {
                    compared++;
                    // A stored default the reader rejects (e.g. an empty text) also reads as the fallback.
                    Object declared = setting.parse(definition.defaultValue()).map(Object.class::cast)
                            .orElse(setting.fallback());
                    if (!declared.equals(setting.fallback())) {
                        mismatches.add(definition.key() + ": declared " + definition.defaultValue()
                                + ", read when missing " + setting.fallback());
                    }
                }
            }
        }
        assertThat(compared).isGreaterThan(100);
        assertThat(mismatches).isEmpty();
    }
}
