package com.javaboard.dto.analytics;

/**
 * How far the site is connected to Google Analytics.
 *
 * @param measuring  whether the pages send visits (a measurement ID is set)
 * @param keyNamed   whether the server names a key file
 * @param keyEmail   the address of the key's account, or {@code null} while the file cannot be read
 * @param propertyId the property to read, or an empty string
 */
public record GoogleAnalyticsSetup(boolean measuring, boolean keyNamed, String keyEmail, String propertyId) {

    /** Whether there is all it takes to ask Google. */
    public boolean ready() {
        return keyEmail != null && !propertyId.isEmpty();
    }
}
