package com.javaboard.service.attendance;

import com.javaboard.exception.BusinessException;
import com.javaboard.service.point.PointSettings;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.random.RandomGenerator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AttendanceRulesTest {

    private final AttendanceSettings settings = mock(AttendanceSettings.class);
    private final PointSettings points = mock(PointSettings.class);

    /** Draws the given values in order: first the drawn length (bound = the limit), then the random points. */
    private static RandomGenerator drawing(int... values) {
        var next = new int[]{0};
        return new RandomGenerator() {
            @Override
            public long nextLong() {
                throw new UnsupportedOperationException();
            }

            @Override
            public int nextInt(int bound) {
                return values[next[0]++];
            }
        };
    }

    private AttendanceRules rules(int... values) {
        when(settings.greetingLength()).thenReturn(20);
        when(settings.minPoints()).thenReturn(1);
        when(settings.maxPoints()).thenReturn(10);
        when(settings.multiplier()).thenReturn(5);
        when(settings.arrivalBonus(1)).thenReturn(100);
        when(settings.streakBonus(7)).thenReturn(50);
        when(points.enabled()).thenReturn(true);
        return new AttendanceRules(settings, points, drawing(values));
    }

    @Test
    void aMatchedLengthMultipliesTheRandomPointsAndBonusesAreAdded() {
        // drawn length 1 + 6 = 7, random points 1 + 1 = 2
        var matched = rules(6, 1).draw("새해 복많이", 1, 7);
        assertThat(matched.typedLength()).isEqualTo(6);
        var hit = rules(5, 1).draw("새해 복많이", 1, 7);
        assertThat(hit.matched()).isTrue();
        assertThat(hit.total()).as("2 × 5 + 100 + 50").isEqualTo(160);
        assertThat(rules(0, 1).draw("새해 복많이", 3, 2).total()).as("2, no bonus").isEqualTo(2);
    }

    @Test
    void lengthCountsCharactersAsPeopleSeeThem() {
        assertThat(AttendanceRules.length("행복 😀")).isEqualTo(4);
        var rules = rules();
        assertThat(rules.greeting("  안녕  ")).isEqualTo("안녕");
        assertThatThrownBy(() -> rules.greeting("가".repeat(21))).isInstanceOf(BusinessException.class)
                .hasMessage(AttendanceRules.tooLong(20));
        assertThatThrownBy(() -> rules.greeting("   ")).hasMessage(AttendanceRules.GREETING_REQUIRED);
    }

    @Test
    void withPointsOffNothingIsGiven() {
        var rules = rules(0);
        when(points.enabled()).thenReturn(false);
        assertThat(rules.draw("가", 1, 7).total()).as("a draw while the setting changed").isZero();
    }

    @Test
    void bonusesComeFromTheSettings() {
        assertThat(AttendanceSettings.parseBonuses(" 100, 50 ,0")).contains(List.of(100, 50, 0));
        assertThat(AttendanceSettings.parseBonuses("")).contains(List.of());
        assertThat(AttendanceSettings.parseBonuses("1,x")).isEmpty();
        assertThat(AttendanceSettings.parseBonuses("1".repeat(1) + ",1".repeat(AttendanceSettings.MAX_ARRIVALS))).isEmpty();
    }
}
