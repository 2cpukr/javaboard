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

    @Test
    void itIsRememberedForAsLongAsAsked() {
        var tenMinutes = Duration.ofMinutes(10);
        assertThat(pressure.pressedWithin(tenMinutes, at(1))).as("never pressed").isFalse();
        pressure.waiting(at(10));
        pressure.over(at(11));
        assertThat(pressure.pressedWithin(tenMinutes, at(12))).as("only a short wait").isFalse();
        pressure.waiting(at(20));
        pressure.over(at(30));
        assertThat(pressure.pressedWithin(tenMinutes, at(30 + 599))).isTrue();
        assertThat(pressure.pressed(at(30 + 599))).as("no longer busy").isFalse();
        assertThat(pressure.pressedWithin(tenMinutes, at(30 + 600))).isFalse();
    }
}
