package com.javaboard.service.partition;

import java.util.List;

/**
 * A module's month-partitioned log tables kept for a period the administrator sets: a bean of this type adds them to
 * {@link LogRetention} (a site setting in months per period, and the cleanup on the 15th) without changing it.
 */
public interface RetainedLogs {

    /** How long a log is kept unless the administrator sets another period (administrators' own actions: longer). */
    int DEFAULT_MONTHS = 24;

    /**
     * The least months of a log that shows what someone did (who saw, took, changed or tried what): an administrator's
     * account in the wrong hands cannot shorten the period to lose its traces.
     */
    int EVIDENCE_MONTHS = 12;

    /** The least months of every other log. */
    int LEAST_MONTHS = 3;

    /** A kept log: its setting key, the tables it covers, its default and least number of months, its description. */
    record Period(String key, List<String> tables, int defaultMonths, int minMonths, String description) {
    }

    List<Period> retainedLogs();

    /**
     * Called by {@link LogRetention}, outside a transaction (use your own), just before it drops {@code partition} of
     * {@code table} (any kept table; act only on your own), e.g. to settle what the rows still hold. Throwing keeps the
     * partition and raises an admin alert. Administrators dropping a partition by hand do not call it.
     */
    default void beforeDrop(PartitionedTable table, String partition) {
    }
}
