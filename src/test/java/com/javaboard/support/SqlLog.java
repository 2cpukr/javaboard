package com.javaboard.support;

import org.hibernate.resource.jdbc.spi.StatementInspector;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Records the SQL Hibernate runs, on any thread (the test server answers on its own threads), while {@link #during}
 * runs; background jobs that run meanwhile are recorded too, so check for statements a page runs, not exact totals.
 * Turn it on for a test class with
 * {@code @TestPropertySource(properties = "spring.jpa.properties.hibernate.session_factory.statement_inspector=com.javaboard.support.SqlLog")}.
 */
public class SqlLog implements StatementInspector {

    private static volatile List<String> recording;

    public interface Work {
        void run() throws Exception;
    }

    @Override
    public String inspect(String sql) {
        var current = recording;
        if (current != null) {
            current.add(sql);
        }
        return sql;
    }

    /** The statements run while {@code work} ran, in order. */
    public static synchronized List<String> during(Work work) throws Exception {
        var recorded = Collections.synchronizedList(new ArrayList<String>());
        recording = recorded;
        try {
            work.run();
        } finally {
            recording = null;
        }
        return List.copyOf(recorded);
    }
}
