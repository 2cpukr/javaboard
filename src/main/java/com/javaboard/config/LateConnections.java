package com.javaboard.config;

import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.jdbc.datasource.LazyConnectionDataSourceProxy;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;

/**
 * Takes a database connection for a transaction only when its first statement runs, not when it begins. A page whose
 * parts all come from memory (the visitors' copies, {@code service/board/VisitorCache}) then needs no connection, and is
 * shown at once when the pool has none left; nor does a request hold one while it waits for another's read. The same as
 * {@code spring.datasource.connection-fetch=lazy}, which would not go around {@link SpareConnections} (its turn is what
 * must be taken late).
 */
@Component
public class LateConnections implements BeanPostProcessor, Ordered {

    /** The order of the pool's other wrappers, which this one goes around. */
    static final int BEFORE = 0;

    @Override
    public int getOrder() {
        return BEFORE + 1;
    }

    @Override
    public Object postProcessAfterInitialization(Object bean, String beanName) {
        if (DatabaseTimeouts.pool(bean) == null) {
            return bean;
        }
        var late = new LazyConnectionDataSourceProxy();
        late.setTargetDataSource((DataSource) bean);
        // What a new connection has, given here so that it is not asked of the database while the application starts.
        late.setDefaultAutoCommit(true);
        late.setDefaultTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
        return late;
    }
}
