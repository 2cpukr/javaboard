package com.javaboard.config;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/** Pressed only when some thread waited at every moment for a while, and for a while after. */
class ConnectionPressureTest {

    private final ConnectionPressure pressure = new ConnectionPressure();

    private static long at(double seconds) {
        return Duration.ofMillis((long) (seconds * 1000)).toNanos();
    }

    @Test
    void shortWaitsOneAfterAnotherAreNotPressure() {
        for (int second = 0; second < 60; second++) {
            pressure.waiting(at(second));
            pressure.over(at(second + 0.9));
            assertThat(pressure.pressed(at(second + 0.95))).isFalse();
        }
    }

    @Test
    void waitsWithoutAGapArePressureUntilHalfAMinuteAfterTheLast() {
        pressure.waiting(at(0));
        pressure.waiting(at(1));
        assertThat(pressure.pressed(at(1.9))).isFalse();
        assertThat(pressure.pressed(at(2))).isTrue();
        pressure.over(at(10));
        assertThat(pressure.pressed(at(39.9))).isTrue();
        assertThat(pressure.pressed(at(40))).isFalse();
    }
}
