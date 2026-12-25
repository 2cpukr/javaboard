package com.javaboard.dto.attendance;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** The attendance point guide's texts: random points and arrival bonuses with equal neighbouring ranks joined. */
class AttendancePageRulesTest {

    private static AttendancePage.Rules rules(int min, int max, List<Integer> bonuses) {
        return new AttendancePage.Rules(5, 20, min, max, 5, bonuses, 7, 50, true);
    }

    @Test
    void randomPointsReadAsOneNumberOrARange() {
        assertThat(rules(3, 3, List.of()).randomText()).isEqualTo("3점");
        assertThat(rules(1, 10, List.of()).randomText()).isEqualTo("1~10점");
    }

    @Test
    void arrivalBonusesJoinEqualRanksAndSkipZero() {
        assertThat(rules(1, 10, List.of(100, 50, 30, 10, 10, 10, 10, 10, 10, 10)).arrivalText())
                .isEqualTo("1등 100점, 2등 50점, 3등 30점, 4~10등 10점");
        assertThat(rules(1, 10, List.of(0, 0, 20)).arrivalText()).isEqualTo("3등 20점");
        assertThat(rules(1, 10, List.of(5)).arrivalText()).isEqualTo("1등 5점");
        assertThat(rules(1, 10, List.of(0, 0)).arrivalText()).isEmpty();
        assertThat(rules(1, 10, List.of()).arrivalText()).isEmpty();
    }
}
