package com.javaboard.config;

import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.jdbc.datasource.DelegatingDataSource;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;

/**
 * Times every statement the application sends to the database and tells a {@link Listener} about the ones worth a
 * record: a statement the database cancelled (its time limit or its wait for a lock ran out,
 * {@link DatabaseTimeouts}) and one that took at least the threshold given to {@link #watch}. Nothing is reported
 * until {@link #watch} is called ({@code service/slowquery/SlowQueryLog} does at start-up, with the site setting), so
 * the migrations and start-up are left alone. The listener runs on the thread that ran the statement, right after it,
 * and must neither throw nor use the database.
 * <p>
 * The connection pool (Hikari) is wrapped once at start-up; each connection and statement it hands out goes through a
 * thin proxy that reads the clock around {@code execute*} calls only.
 */
@Component
public class StatementWatch implements BeanPostProcessor, Ordered {

    /** Why a statement is reported. */
    public enum Outcome {
        /** The database cancelled it: it ran longer than the statement time limit (SQLSTATE 57014). */
        STATEMENT_TIMEOUT,
        /** The database cancelled it: it waited longer than the lock wait limit (SQLSTATE 55P03). */
        LOCK_TIMEOUT,
        /** It finished, after at least the threshold. */
        SLOW
    }

    /** Told about a reported statement: its SQL as sent (placeholders, not values) and how long it took. */
    @FunctionalInterface
    public interface Listener {
        void statement(Outcome outcome, String sql, Duration took);
    }

    private static final String QUERY_CANCELED = "57014";
    private static final String LOCK_NOT_AVAILABLE = "55P03";
    private static final Class<?>[] CONNECTION = {Connection.class};

    private volatile Listener listener;
    /** Nanoseconds from which a finished statement is slow; {@link Long#MAX_VALUE} when slow ones are not reported. */
    private volatile long slowNanos = Long.MAX_VALUE;

    /**
     * Starts or changes the reporting: cancelled statements always, finished ones from {@code slowFrom} (zero or
     * negative: never).
     */
    public void watch(Listener listener, Duration slowFrom) {
        this.slowNanos = slowFrom.isZero() || slowFrom.isNegative() ? Long.MAX_VALUE : slowFrom.toNanos();
        this.listener = listener;
    }

    /** With the other wrappers of the pool, before {@link LateConnections}. */
    @Override
    public int getOrder() {
        return LateConnections.BEFORE;
    }

    @Override
    public Object postProcessAfterInitialization(Object bean, String beanName) {
        return DatabaseTimeouts.pool(bean) != null ? new Watched((DataSource) bean) : bean;
    }

    private final class Watched extends DelegatingDataSource {

        Watched(DataSource pool) {
            super(pool);
        }

        @Override
        public Connection getConnection() throws SQLException {
            return watched(super.getConnection());
        }

        @Override
        public Connection getConnection(String username, String password) throws SQLException {
            return watched(super.getConnection(username, password));
        }
    }

    private Connection watched(Connection connection) {
        return (Connection) Proxy.newProxyInstance(Connection.class.getClassLoader(), CONNECTION,
                new ConnectionHandler(connection));
    }

    /** Passes a proxy's call on to the object behind it, and that object's own exception back. */
    static Object call(Object target, Method method, Object[] args) throws Throwable {
        try {
            return method.invoke(target, args);
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }

    /** Hands out watched statements; everything else goes straight to the connection. */
    private final class ConnectionHandler implements InvocationHandler {

        private final Connection connection;

        ConnectionHandler(Connection connection) {
            this.connection = connection;
        }

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            var result = call(connection, method, args);
            return switch (method.getName()) {
                case "prepareStatement" -> statement(PreparedStatement.class, result, (String) args[0]);
                case "prepareCall" -> statement(CallableStatement.class, result, (String) args[0]);
                case "createStatement" -> statement(Statement.class, result, null);
                default -> result;
            };
        }

        private Object statement(Class<?> type, Object statement, String sql) {
            return Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                    new StatementHandler((Statement) statement, sql));
        }
    }

    /** Reads the clock around {@code execute*}; the SQL is the prepared one, or the one given to the call. */
    private final class StatementHandler implements InvocationHandler {

        private final Statement statement;
        private final String prepared;

        StatementHandler(Statement statement, String prepared) {
            this.statement = statement;
            this.prepared = prepared;
        }

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            var told = listener;
            if (told == null || !method.getName().startsWith("execute")) {
                return call(statement, method, args);
            }
            long started = System.nanoTime();
            try {
                var result = call(statement, method, args);
                long took = System.nanoTime() - started;
                if (took >= slowNanos) {
                    tell(told, Outcome.SLOW, args, took);
                }
                return result;
            } catch (SQLException e) {
                var outcome = outcome(e);
                if (outcome != null) {
                    tell(told, outcome, args, System.nanoTime() - started);
                }
                throw e;
            }
        }

        private void tell(Listener told, Outcome outcome, Object[] args, long nanos) {
            var sql = prepared != null ? prepared : args != null && args.length > 0 && args[0] instanceof String given ? given : "";
            try {
                told.statement(outcome, sql, Duration.ofNanos(nanos));
            } catch (RuntimeException ignored) {
                // A record that could not be kept must not fail the statement.
            }
        }
    }

    public static Outcome outcome(SQLException error) {
        for (SQLException each = error; each != null; each = each.getNextException()) {
            if (QUERY_CANCELED.equals(each.getSQLState())) {
                return Outcome.STATEMENT_TIMEOUT;
            }
            if (LOCK_NOT_AVAILABLE.equals(each.getSQLState())) {
                return Outcome.LOCK_TIMEOUT;
            }
        }
        return null;
    }
}
