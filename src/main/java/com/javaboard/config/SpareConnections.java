package com.javaboard.config;

import com.zaxxer.hikari.HikariDataSource;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.jdbc.datasource.DelegatingDataSource;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.SQLTransientConnectionException;
import java.time.Duration;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Keeps a few of the pool's connections for the threads that hold one already. Some work needs a second connection
 * while the first is still out: what follows a commit (its listeners run before the transaction gives its connection
 * back) and what is committed apart from the transaction around it ({@code repository/common/NewTransaction}). If any
 * thread could take any connection, all of them could be held by threads that each wait for one more, and none would
 * go on until the wait runs out.
 * <p>
 * So a thread takes a turn for its first connection: at most (pool size - spare) threads have one, and the next waits
 * for its turn as long as it would wait for a connection ({@code spring.datasource.hikari.connection-timeout}). A
 * second connection needs no turn: with the spare ones there is always a free one, or one that a working thread is
 * about to give back. One connection in five is spare, at least one (none in a pool of one).
 * <p>
 * This counts on a thread holding two at most. Nothing in the application holds three; keep it so (no
 * {@code NewTransaction} inside another).
 */
@Component
public class SpareConnections implements BeanPostProcessor, Ordered {

    private static final int ONE_IN = 5;
    /** HikariCP's own pool size, which it only fills in when it starts and none was set. */
    private static final int HIKARI_SIZE = 10;

    /** With the other wrappers of the pool, before {@link LateConnections}. */
    @Override
    public int getOrder() {
        return LateConnections.BEFORE;
    }

    @Override
    public Object postProcessAfterInitialization(Object bean, String beanName) {
        var pool = DatabaseTimeouts.pool(bean);
        return pool != null ? new InTurn((DataSource) bean, pool) : bean;
    }

    static int spareOf(int size) {
        return size > 1 ? Math.max(1, size / ONE_IN) : 0;
    }

    /** The pool, whose connections threads that have none take turns for; everything else is the pool's own. */
    public static final class InTurn extends DelegatingDataSource {

        private final HikariDataSource pool;
        private final int spare;
        private final Semaphore turns;
        private final ConnectionPressure pressure = new ConnectionPressure();
        /** How many connections each thread has now. */
        private final ThreadLocal<AtomicInteger> held = ThreadLocal.withInitial(AtomicInteger::new);

        InTurn(DataSource source, HikariDataSource pool) {
            super(source);
            int size = pool.getMaximumPoolSize() > 0 ? pool.getMaximumPoolSize() : HIKARI_SIZE;
            this.pool = pool;
            this.spare = spareOf(size);
            // Not a fair one: a turn kept for the thread that waits longest goes unused until that thread runs, which
            // cost a busy server a quarter of its pages (measured with 40 members opening pages without a pause).
            this.turns = new Semaphore(size - spare);
        }

        /** How many of the pool's connections only a thread that has one already gets. */
        public int spare() {
            return spare;
        }

        /** How many threads wait for their turn now. */
        public int waiting() {
            return turns.getQueueLength();
        }

        /** Whether requests have been waiting for a connection for a while ({@link ConnectionPressure}). */
        public boolean pressed() {
            return pressure.pressed(System.nanoTime());
        }

        /** Whether requests waited so at some moment of the last {@code lately}. */
        public boolean pressedWithin(Duration lately) {
            return pressure.pressedWithin(lately, System.nanoTime());
        }

        @Override
        public Connection getConnection() throws SQLException {
            var mine = held.get();
            boolean first = mine.get() == 0;
            if (first) {
                takeTurn();
            }
            try {
                var connection = new HeldConnection(super.getConnection(), mine, first ? turns : null);
                return (Connection) Proxy.newProxyInstance(Connection.class.getClassLoader(),
                        new Class<?>[]{Connection.class}, connection);
            } catch (Throwable e) {
                if (first) {
                    turns.release();
                }
                throw e;
            }
        }

        /** Fails the way HikariCP does when no connection comes free, so that logs and callers tell both alike. */
        private void takeTurn() throws SQLException {
            if (turns.tryAcquire()) {
                return;
            }
            pressure.waiting(System.nanoTime());
            long limit = pool.getConnectionTimeout();
            try {
                if (!turns.tryAcquire(limit, TimeUnit.MILLISECONDS)) {
                    throw new SQLTransientConnectionException(pool.getPoolName()
                            + " - Connection is not available, request timed out after " + limit
                            + "ms waiting for a turn (spare=" + spare + ", waiting=" + waiting() + ")");
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new SQLException(pool.getPoolName() + " - Interrupted while waiting for a turn", e);
            } finally {
                if (!turns.hasQueuedThreads()) {
                    pressure.over(System.nanoTime());
                }
            }
        }
    }

    /** Counts a connection as its thread's until it is closed (once), which ends the turn the thread took for it. */
    private static final class HeldConnection implements InvocationHandler {

        private final Connection connection;
        private final AtomicInteger held;
        private final Semaphore turns;
        private final AtomicBoolean closed = new AtomicBoolean();

        /** @param turns where the turn goes back to, {@code null} when none was taken */
        HeldConnection(Connection connection, AtomicInteger held, Semaphore turns) {
            this.connection = connection;
            this.held = held;
            this.turns = turns;
            held.incrementAndGet();
        }

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            try {
                return StatementWatch.call(connection, method, args);
            } finally {
                if (method.getName().equals("close") && closed.compareAndSet(false, true)) {
                    held.decrementAndGet();
                    if (turns != null) {
                        turns.release();
                    }
                }
            }
        }
    }
}
