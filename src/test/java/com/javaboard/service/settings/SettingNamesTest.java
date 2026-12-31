package com.javaboard.service.settings;

import com.javaboard.support.WebIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.Objects;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The short names the settings screen calls the settings by (setting-names/*.txt). */
class SettingNamesTest extends WebIntegrationTest {

    @Autowired
    private SettingNames names;

    @Autowired
    private SiteSettingRegistry registry;

    /** A new setting that is changed on the settings screen gets a line in core.txt, one of a mini game in minigames.txt, one of a feature's own screen in screens.txt. */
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

    /** What a setting hangs on is a setting with that choice, so that a renamed one is not hidden for good. */
    @Test
    void whatASettingHangsOnIsAChoiceOfAnotherSetting() {
        assertThat(names.keys()).allSatisfy(key -> {
            var name = names.of(key).orElseThrow();
            for (var when : Stream.of(name.when(), name.titleWhen()).filter(Objects::nonNull).toList()) {
                assertThat(registry.find(when.key()).orElseThrow().choices()).as(key).anySatisfy(choice -> assertThat(choice.value()).isEqualTo(when.value()));
            }
        });
        assertThat(names.keys()).as("some do").anySatisfy(key -> assertThat(names.of(key).orElseThrow().titleWhen()).isNotNull());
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
                d = 코드 | lines 12
                """);
        assertThat(read.of("a.on").orElseThrow().fewestLines()).isEqualTo(2);
        assertThat(read.of("d")).hasValueSatisfying(code -> assertThat(code.lines()).isTrue())
                .hasValueSatisfying(code -> assertThat(code.fewestLines()).isEqualTo(12));
        assertThat(read.of("a.on")).contains(new SettingNames.Name("사진", "사진", "lines", null, null, null, null));
        assertThat(read.of("a.max")).contains(new SettingNames.Name("사진", "한 통에", "장까지", "a.on", null, null, null));
        assertThat(read.of("c")).isEmpty();
        var ranged = new SettingNames("""
                a.mode = 방식
                [범위 ? a.mode = b]
                a.min ~ a.max = 글자 수 | 자 ? a.mode = c
                """);
        var when = new SettingNames.When("a.mode", "c");
        var titleWhen = new SettingNames.When("a.mode", "b");
        assertThat(ranged.of("a.min")).contains(new SettingNames.Name("범위", "글자 수", "자", null, "a.max", when, titleWhen));
        assertThat(ranged.of("a.max")).contains(new SettingNames.Name("범위", "글자 수 최대", "자", null, null, when, titleWhen));
        assertThat(ranged.keys().stream().sorted(ranged.order().reversed())).containsExactly("a.max", "a.min", "a.mode");
        assertThatThrownBy(() -> new SettingNames("a = 하나\na = 둘")).hasMessageContaining("named twice: a");
        assertThatThrownBy(() -> new SettingNames("[]\n> a = 하나")).hasMessageContaining("Not a setting's name");
    }
}
