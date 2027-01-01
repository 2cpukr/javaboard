package com.javaboard.dto.analytics;

/** What the connection buttons of the Google Analytics screen get back. */
public final class GoogleAnalyticsAnswers {

    private GoogleAnalyticsAnswers() {
    }

    /** Google's address to go on to. */
    public record Consent(String url) {
    }

    /** @param told whether Google took the permission back too */
    public record Disconnected(boolean told) {
    }
}
