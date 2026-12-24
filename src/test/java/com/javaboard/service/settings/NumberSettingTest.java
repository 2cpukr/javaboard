package com.javaboard.service.settings;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** A stored number is always read as one its feature can use, whatever is in the database. */
class NumberSettingTest {

    private final NumberSetting setting = new NumberSetting("test.number", 30, 5, 100);

    @Test
    void readsTheStoredNumberKeptInItsRange() {
        assertThat(setting.read(" 42 ")).isEqualTo(42);
        assertThat(setting.read("4")).isEqualTo(5);
        assertThat(setting.read("99999999999")).isEqualTo(100);
    }

    @Test
    void aMissingOrUnreadableValueIsTheDefault() {
        assertThat(setting.read(null)).isEqualTo(30);
        assertThat(setting.read("")).isEqualTo(30);
        assertThat(setting.read("many")).isEqualTo(30);
    }

    @Test
    void theDefaultMustBeInTheRange() {
        assertThatThrownBy(() -> new NumberSetting("test.number", 4, 5, 100)).isInstanceOf(IllegalArgumentException.class);
    }
}
