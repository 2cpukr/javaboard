package com.javaboard.config;

import com.javaboard.config.SpareConnections.InTurn;
import com.javaboard.service.system.DatabaseErrors;
import com.javaboard.support.InParallel;
import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.SQLTransientConnectionException;
import java.time.Duration;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Threads that have a connection always get their second one; the ones without wait for their turn. */
class SpareConnectionsTest {

    private static final Duration LONG = Duration.ofSeconds(5);
    /** The shortest wait HikariCP allows. */
    private static final Duration SHORT = Duration.ofMillis(250);

    private final ExecutorService others = Executors.newCachedThreadPool();
    private HikariDataSource pool;

    @AfterEach
    void close() {
        others.shutdownNow();
        if (pool != null) {
            pool.close();
        }
    }

    @Test
    void theLastConnectionIsLeftForTheThreadThatHasOne() throws Exception {
        var shared = shared(2, LONG);
        var first = shared.getConnection();

        var next = other(shared);
        waitUntilWaiting(shared, 1);
        try (var second = shared.getConnection()) {
            assertThat(second.isValid(1)).isTrue();
            assertThat(next).isNotDone();
        }
        assertThat(next).isNotDone();

        first.close();
        next.get(5, TimeUnit.SECONDS).close();
        assertThat(shared.waiting()).isZero();
        assertThat(pool.getHikariPoolMXBean().getActiveConnections()).isZero();
    }

    @Test
    void threadsInParallelThatAllNeedTwoDoNotWaitForEachOther() throws Exception {
        var shared = shared(3, Duration.ofSeconds(2));

        var answers = InParallel.run(12, n -> {
            try (var first = shared.getConnection()) {
                Thread.sleep(20); // long enough for the others to take what they can get
                try (var second = shared.getConnection()) {
                    return first.isValid(1) && second.isValid(1);
                }
            }
        });

        assertThat(answers).hasSize(12).containsOnly(true);
    }

    @Test
    void theWaitForATurnEndsLikeTheWaitForAConnectionAndCostsNoTurn() throws Exception {
        var shared = shared(2, SHORT);
        try (var held = shared.getConnection()) {
            assertThat(held.isValid(1)).isTrue();
            assertThatThrownBy(() -> other(shared).get(5, TimeUnit.SECONDS)).isInstanceOf(ExecutionException.class)
                    .cause().isInstanceOf(SQLTransientConnectionException.class)
                    .hasMessageContaining("Connection is not available, request timed out after 250ms")
                    .satisfies(error -> assertThat(DatabaseErrors.noConnection(error)).isTrue());
        }
        other(shared).get(5, TimeUnit.SECONDS).close();
    }

    @Test
    void closingAConnectionTwiceGivesBackOneTurn() throws Exception {
        var shared = shared(2, LONG);
        var closedTwice = shared.getConnection();
        closedTwice.close();
        closedTwice.close();
        assertThat(closedTwice.isClosed()).isTrue();

        try (var held = shared.getConnection()) {
            var next = other(shared);
            waitUntilWaiting(shared, 1);
            held.close();
            next.get(5, TimeUnit.SECONDS).close();
        }
    }

    @Test
    void thePoolIsPressedOnceAThreadHasWaitedForAWhile() throws Exception {
        var shared = shared(2, LONG);
        try (var held = shared.getConnection()) {
            var next = other(shared);
            waitUntilWaiting(shared, 1);
            assertThat(shared.pressed()).as("full for a moment").isFalse();
            Thread.sleep(ConnectionPressure.SETTLE.toMillis() + 50);
            assertThat(shared.pressed()).isTrue();
            held.close();
            next.get(5, TimeUnit.SECONDS).close();
        }
        assertThat(shared.pressed()).as("not over at once").isTrue();
    }

    /** What a thread hands over and another closes is given back to where it came from. */
    @Test
    void aConnectionMayBeClosedByAnotherThread() throws Exception {
        var shared = shared(2, SHORT);
        for (int i = 0; i < 3; i++) {
            other(shared).get(5, TimeUnit.SECONDS).close();
        }
        try (var held = shared.getConnection()) {
            assertThatThrownBy(() -> other(shared).get(5, TimeUnit.SECONDS)).hasMessageContaining("waiting for a turn");
            assertThat(held.isValid(1)).isTrue();
        }
    }

    @Test
    void aConnectionThatCannotBeMadeCostsNoTurn() {
        var shared = shared(2, SHORT);
        pool.setJdbcUrl("jdbc:h2:mem:spare-connections-gone;IFEXISTS=TRUE");
        for (int i = 0; i < 2; i++) {
            assertThatThrownBy(shared::getConnection).isInstanceOf(SQLException.class)
                    .hasMessageContaining("spare-connections-gone");
        }
    }

    @Test
    void oneConnectionInFiveIsSpare() {
        assertThat(SpareConnections.spareOf(1)).isZero();
        assertThat(SpareConnections.spareOf(2)).isEqualTo(1);
        assertThat(SpareConnections.spareOf(9)).isEqualTo(1);
        assertThat(SpareConnections.spareOf(10)).isEqualTo(2);
        assertThat(SpareConnections.spareOf(50)).isEqualTo(10);
        // Without a size HikariCP makes ten.
        assertThat(shared(-1, SHORT).spare()).isEqualTo(2);
    }

    @Test
    void onlyAPoolIsShared() {
        assertThat(new SpareConnections().postProcessAfterInitialization("another bean", "name")).isEqualTo("another bean");
    }

    private InTurn shared(int size, Duration wait) {
        pool = new HikariDataSource();
        pool.setJdbcUrl("jdbc:h2:mem:spare-connections");
        if (size > 0) {
            pool.setMaximumPoolSize(size);
        }
        pool.setConnectionTimeout(wait.toMillis());
        return (InTurn) new SpareConnections().postProcessAfterInitialization(pool, "dataSource");
    }

    /** Another thread's first connection. */
    private Future<Connection> other(InTurn shared) {
        return others.submit(() -> shared.getConnection());
    }

    private static void waitUntilWaiting(InTurn shared, int threads) throws InterruptedException {
        long end = System.nanoTime() + LONG.toNanos();
        while (shared.waiting() != threads && System.nanoTime() < end) {
            Thread.sleep(5);
        }
        assertThat(shared.waiting()).isEqualTo(threads);
    }
}
