package com.javaboard.service.settings;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SiteSettingRegistryTest {

    @Test
    void collectsTheDefinitionsOfEveryOwner() {
        var registry = new SiteSettingRegistry(List.of(
                () -> List.of(SiteSettingDefinition.text("a.one", "1", "first")),
                () -> List.of(SiteSettingDefinition.bool("a.two", true, "second"))));

        assertThat(registry.all()).extracting(SiteSettingDefinition::key).containsExactlyInAnyOrder("a.one", "a.two");
        assertThat(registry.find("a.two")).hasValueSatisfying(definition -> {
            assertThat(definition.valueType()).isEqualTo("BOOLEAN");
            assertThat(definition.defaultValue()).isEqualTo("true");
        });
        assertThat(registry.find("a.three")).isEmpty();
    }

    @Test
    void aKeyDefinedTwiceStopsStartup() {
        SiteSettingDefinitions owner = () -> List.of(SiteSettingDefinition.text("a.one", "", ""));
        assertThatThrownBy(() -> new SiteSettingRegistry(List.of(owner, owner)))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("a.one");
    }

    @Test
    void textAndBooleanDefinitionsNormalizeValues() {
        var text = SiteSettingDefinition.text("a.text", "", "");
        assertThat(text.normalize(" any value ")).contains(" any value ");

        var bool = SiteSettingDefinition.bool("a.bool", false, "");
        assertThat(bool.normalize(" TRUE ")).contains("true");
        assertThat(bool.normalize("false")).contains("false");
        assertThat(bool.normalize("yes")).isEmpty();
        assertThat(bool.normalize(null)).isEmpty();
    }

    @Test
    void thePageSizeMustBeAWholeNumberInRange() {
        assertThat(pageSize(" 30 ")).contains("30");
        assertThat(pageSize("1")).contains("1");
        assertThat(pageSize("100")).contains("100");
        assertThat(pageSize("0")).isEmpty();
        assertThat(pageSize("101")).isEmpty();
        assertThat(pageSize("2.5")).isEmpty();
        assertThat(pageSize("abc")).isEmpty();
    }

    /** What the admin page-size setting accepts (its {@link SiteSettingDefinition#number} range). */
    private static java.util.Optional<String> pageSize(String value) {
        return SiteSettingDefinition.wholeNumber(value, AdminListSettings.MIN_PAGE_SIZE, AdminListSettings.MAX_PAGE_SIZE);
    }
}
