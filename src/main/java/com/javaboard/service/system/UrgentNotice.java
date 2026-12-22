package com.javaboard.service.system;

/**
 * Published by {@link DatabaseWatch} for administrators to be told of at once and without the database, which is what is
 * in trouble (긴급 알림 sends it to the recipients it remembers). Listeners must not throw.
 */
public record UrgentNotice(String title, String message) {
}
