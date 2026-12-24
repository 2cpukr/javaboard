package com.javaboard.service.common;

import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** What every request asks for must not hold each of them when the database does not answer. */
class KeptValueTest {

    private static final Instant START = Instant.parse("2026-12-22T00:00:00Z");

    private final AtomicInteger reads = new AtomicInteger();
    private final KeptValue<String> value = new KeptValue<>(Duration.ofSeconds(30));

    @Test
    void aValueThatCannotBeReadStaysAndIsAskedForAgainOnlyLater() {
        assertThat(at(0, () -> "first")).isEqualTo("first");
        assertThat(at(29, () -> "second")).isEqualTo("first");
        assertThat(at(31, this::fail)).isEqualTo("first");
        assertThat(at(40, this::fail)).isEqualTo("first");
        assertThat(reads).hasValue(2);
        assertThat(at(42, () -> "second")).isEqualTo("second");
        assertThat(reads).hasValue(3);

        value.clear();
        assertThatThrownBy(() -> at(43, this::fail)).isInstanceOf(IllegalStateException.class);
        assertThat(at(43, () -> "third")).isEqualTo("third");
    }

    @Test
    void insideATransactionTheFailureIsThrownOnceAndTheLastValueUsedAfter() {
        at(0, () -> "first");
        TransactionSynchronizationManager.setActualTransactionActive(true);
        try {
            assertThatThrownBy(() -> at(31, this::fail)).hasMessage("no connection");
            assertThat(at(32, this::fail)).isEqualTo("first");
        } finally {
            TransactionSynchronizationManager.clear();
        }
    }

    @Test
    void whileOneRequestReadsTheOthersUseTheLastValue() throws Exception {
        at(0, () -> "first");
        var reading = new CountDownLatch(1);
        var answer = new CountDownLatch(1);
        var one = CompletableFuture.supplyAsync(() -> at(31, () -> {
            reading.countDown();
            await(answer);
            return "second";
        }));
        await(reading);
        assertThat(at(31, () -> "other")).isEqualTo("first");
        answer.countDown();
        assertThat(one.get(5, TimeUnit.SECONDS)).isEqualTo("second");
        assertThat(at(32, () -> "other")).isEqualTo("second");
    }

    @Test
    void aValueReadWhileItWasClearedIsNotKept() {
        assertThat(at(0, () -> clearedMeanwhile("before the change"))).isEqualTo("before the change");
        assertThat(at(1, () -> "after")).isEqualTo("after");
        assertThat(at(2, () -> "later")).isEqualTo("after");

        assertThat(at(32, () -> clearedMeanwhile("before the change"))).isEqualTo("before the change");
        assertThat(at(33, () -> "after")).isEqualTo("after");
    }

    @Test
    void aFailedReadDoesNotBringBackAClearedValue() {
        at(0, () -> "first");
        assertThat(at(31, () -> clearedMeanwhile(null))).isEqualTo("first");
        assertThat(at(32, () -> "second")).isEqualTo("second");
    }

    @Test
    void clearIfClearsWhatMatchesAndWhatIsStillBeingRead() {
        at(0, () -> "first");
        value.clearIf("other"::equals);
        assertThat(at(1, () -> "second")).isEqualTo("first");
        value.clearIf("first"::equals);
        assertThat(at(2, () -> "second")).isEqualTo("second");

        at(33, () -> {
            value.clearIf("other"::equals);
            return "third";
        });
        assertThat(at(34, () -> "fourth")).isEqualTo("fourth");
    }

    /** A read during which the value is cleared; {@code null}: one that then fails. */
    private String clearedMeanwhile(String read) {
        value.clear();
        return read == null ? fail() : read;
    }

    @Test
    void aZeroTimeToLiveReadsEveryTime() {
        var none = new KeptValue<String>(Duration.ZERO);
        assertThat(none.get(START, () -> "first")).isEqualTo("first");
        assertThat(none.get(START, () -> "second")).isEqualTo("second");
    }

    private String at(int second, Supplier<String> read) {
        return value.get(START.plusSeconds(second), () -> {
            reads.incrementAndGet();
            return read.get();
        });
    }

    private String fail() {
        throw new IllegalStateException("no connection");
    }

    private static void await(CountDownLatch latch) {
        try {
            assertThat(latch.await(5, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }
}
