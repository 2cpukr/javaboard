package com.javaboard.service.settings;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

/** One decimal place is kept, anything finer, out of range or not plain digits is refused. */
class DecimalSettingTest {

    private final DecimalSetting setting = new DecimalSetting("test.decimal", "2.5", 1, 100);

    @Test
    void savedValuesAreCheckedAndStoredWithoutNeedlessZeros() {
        var definition = setting.definition("설명", "안 됩니다.");
        assertThat(definition.defaultValue()).isEqualTo("2.5");
        assertThat(definition.normalize(" 1.5 ")).hasValue("1.5");
        assertThat(definition.normalize("2.0")).hasValue("2");
        assertThat(definition.normalize("10")).hasValue("10");
        for (var refused : new String[]{null, "", "1.25", "0.9", "100.1", "-1", "1e1", "1,5", "두 배"}) {
            assertThat(definition.normalize(refused)).as(refused).isEmpty();
        }
    }

    @Test
    void aStoredValueIsClampedOrTheDefault() {
        assertThat(setting.read("3")).isEqualTo(new BigDecimal("3"));
        assertThat(setting.read("0.2")).isEqualTo(new BigDecimal("1"));
        assertThat(setting.read("500")).isEqualTo(new BigDecimal("100"));
        assertThat(setting.read("없음")).isEqualTo(new BigDecimal("2.5"));
        assertThat(setting.read(null)).isEqualTo(new BigDecimal("2.5"));
    }
}
