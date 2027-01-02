package com.javaboard.dto.errorlog;

/**
 * One server error for administrators, without its stack trace (read when it is opened).
 *
 * @param type          the exception's simple class name
 * @param fullType      the exception's class name with its package
 * @param hasStackTrace whether a stack trace is kept
 * @param named         whether {@code member} is a masked nickname (not opened, a visitor or someone gone)
 */
public record ServerErrorView(Long id, String time, int status, String method, String path, String type,
                              String fullType, String message, boolean hasStackTrace, String member, boolean named, String ipAddress,
                              String userAgent) {

    /** What {@code member} says of a visitor. */
    public static final String VISITOR = "-";
}
