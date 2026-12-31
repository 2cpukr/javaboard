package com.javaboard.service.modulelog;

import java.time.Instant;

/**
 * Keeps the records of a module of its own (a shop, for one) apart from the site's: declared as a bean by the module,
 * it receives what the core would otherwise write to its own logs about the module's addresses and jobs (server errors,
 * unknown addresses, attacks, sign-ins at the module's admin door, refusals, request limits, slow queries, job runs), and the
 * core writes nothing of them. The core's admin alerts of single records (a server error, a request limit, a failed
 * job) are not raised either: telling its administrators is the module's. See {@link ModuleLogRouter}.
 */
public interface ModuleLogs {

    /**
     * Whether requests to {@code path} are the module's: the path without the context, or the first segment of the
     * admin door the request came through ({@code /shop-admin}).
     */
    boolean ownsPath(String path);

    /** The package of the module's classes, whose scheduled jobs are its own, like {@code com.javaboard.shop}. */
    String jobPackage();

    /**
     * Keeps a record. Called on the thread it happened on or on the writer's, maybe within a transaction of the core's
     * that only holds this record; one that throws is reported in the application log and lost.
     */
    void write(ModuleLogRecord record);

    /** Refused sign-ins kept since {@code since}, so that the core's watch for many of them counts these too. */
    long signInFailuresSince(Instant since);
}
