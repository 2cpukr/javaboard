package com.javaboard.service.partition;

import java.util.List;

/**
 * A module's month-partitioned log tables kept for a period the administrator sets: a bean of this type adds them to
 * {@link LogRetention} (a site setting in months per period, and the cleanup on the 15th) without changing it.
 */
public interface RetainedLogs {

    /** A kept log: its setting key, the tables it covers, its default and least number of months, its description. */
    record Period(String key, List<String> tables, int defaultMonths, int minMonths, String description) {
    }

    List<Period> retainedLogs();
}
