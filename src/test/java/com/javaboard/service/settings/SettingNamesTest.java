package com.javaboard.service.settings;

import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The short names the settings screen calls the settings by (setting-names/core.txt). */
class SettingNamesTest extends WebIntegrationTest {

    @Autowired
    private SettingNames names;

    @Autowired
    private SiteSettingRegistry registry;

    /** A new setting that is changed on the settings screen gets a line in core.txt, one of a mini game in minigames.txt. */
    @Test
    void everySettingOfTheSettingsScreenHasAShortName() {
        assertThat(registry.all()).allSatisfy(setting -> {
            if (registry.page(setting.key()).filter(page -> !page.equals("/admin/minigames")).isEmpty()) {
                assertThat(names.of(setting.key())).as("setting-names: " + setting.key()).isPresent();
            }
        });
        assertThat(names.keys()).allSatisfy(key -> {
            assertThat(registry.isSystem(key)).as(key + " is a setting").isTrue();
            var name = names.of(key).orElseThrow();
            assertThat(name.name()).as(key).isNotBlank().hasSizeLessThanOrEqualTo(24);
            if (name.under() != null) {
                assertThat(registry.find(name.under()).orElseThrow().valueType()).as(name.under() + " is a switch").isEqualTo("BOOLEAN");
            }
        });
    }

    /** Two of one name under one title could not be told apart. */
    @Test
    void noTwoSettingsUnderOneTitleHaveTheSameName() {
        assertThat(names.keys().stream().map(key -> place(key) + "/" + names.of(key).orElseThrow().title()
                + "/" + names.of(key).orElseThrow().name())).doesNotHaveDuplicates();
    }

    /** The group of the settings screen, or the game with a screen's tab of its own. */
    private String place(String key) {
        return registry.page(key).isPresent() ? key.substring(0, key.lastIndexOf('.')) : registry.startingGroup(key).orElse("");
    }

    @Test
    void aFileOfNamesIsReadLineByLine() {
        var read = new SettingNames("""
                # note
                [사진]
                a.on = 사진 | lines
                > a.max = 한 통에 | 장까지
                [ ]
                b = 이름
                """);
        assertThat(read.of("a.on")).contains(new SettingNames.Name("사진", "사진", "lines", null));
        assertThat(read.of("a.max")).contains(new SettingNames.Name("사진", "한 통에", "장까지", "a.on"));
        assertThat(read.of("c")).isEmpty();
        assertThatThrownBy(() -> new SettingNames("a = 하나\na = 둘")).hasMessageContaining("named twice: a");
        assertThatThrownBy(() -> new SettingNames("[]\n> a = 하나")).hasMessageContaining("Not a setting's name");
    }
}
