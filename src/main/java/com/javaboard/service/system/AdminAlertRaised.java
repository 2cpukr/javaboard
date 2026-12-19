package com.javaboard.service.system;

/**
 * Published by {@link AdminAlerts#raise} after the alert is written: {@code first} when it opened a new alert, not when
 * it counted a repeat on an open one. Listeners (e.g. emergency alerts) must not throw.
 */
public record AdminAlertRaised(Long id, String kind, String key, String title, String message, boolean first) {
}
