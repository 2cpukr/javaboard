package com.javaboard.support;

import org.hibernate.resource.jdbc.spi.StatementInspector;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Fails a query that locks rows in a read-only transaction, in every HTTP test: PostgreSQL refuses it ("cannot execute
 * SELECT FOR UPDATE in a read-only transaction") while H2 runs it, so only real sites would meet the error.
 */
public class NoLocksInReadOnly implements StatementInspector {

    /** For {@code @SpringBootTest(properties)}. */
    public static final String PROPERTY =
            "spring.jpa.properties.hibernate.session_factory.statement_inspector=com.javaboard.support.NoLocksInReadOnly";

    @Override
    public String inspect(String sql) {
        if (TransactionSynchronizationManager.isCurrentTransactionReadOnly() && sql.contains(" for ")
                && sql.matches("(?s).* for (no key )?(update|share).*")) {
            throw new IllegalStateException("A read-only transaction locks rows, which PostgreSQL refuses: " + sql);
        }
        return sql;
    }
}
