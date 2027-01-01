package com.javaboard.dto.analytics;

/**
 * How far the site is connected to Google Analytics.
 *
 * @param measuring  whether the pages send visits (a measurement ID is set)
 * @param registered whether the server has the client ID and secret Google gave for this site
 * @param connected  whether a Google account is connected
 * @param email      its address; empty when Google did not tell it
 * @param propertyId the property to read, or an empty string
 */
public record GoogleAnalyticsSetup(boolean measuring, boolean registered, boolean connected, String email, String propertyId) {

    /** Whether there is all it takes to ask Google. */
    public boolean ready() {
        return connected && !propertyId.isEmpty();
    }
}
