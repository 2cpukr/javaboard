package com.javaboard.service.modulelog;

import java.time.Instant;

/**
 * A record handed to a {@link ModuleLogs}. Only what the core's own log of that kind would hold: never a request body or
 * credentials, nor a query string but for the one parameter that made a request an attack ({@code ATTACK}).
 *
 * @param what   the error's type, the audit action, the limit's area or the job's name
 * @param detail the reason, the error's message and stack trace, the statement; or null
 * @param failed whether it is a failure (false: a sign-in or a job that succeeded)
 * @param count  how many times it happened (unknown addresses and attacks are counted per client), else 1
 */
public record ModuleLogRecord(Kind kind, String what, String detail, boolean failed, Integer status, String method,
                              String path, Long userId, String ipAddress, String userAgent, long count, Instant at) {

    public enum Kind {
        SERVER_ERROR, NOT_FOUND, ATTACK, SIGN_IN, REFUSED, RATE_LIMIT, SLOW_QUERY, JOB
    }

    /** A sign-in or a refusal, as the security log has it. */
    public static ModuleLogRecord security(Kind kind, String action, String detail, boolean failed, String path,
                                           Long userId, String ipAddress, String userAgent) {
        return new ModuleLogRecord(kind, action, detail, failed, null, null, path, userId, ipAddress, userAgent, 1,
                Instant.now());
    }
}
