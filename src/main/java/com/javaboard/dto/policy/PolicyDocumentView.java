package com.javaboard.dto.policy;

/**
 * A policy document as shown: its plain text ({@code ""} until written), the day it was last saved ({@code yyyy-MM-dd}
 * in the service time zone, {@code null} until written), how it is agreed to ({@code REQUIRED}, {@code OPTIONAL} or
 * {@code NONE}, with its Korean label) and, for an optional agreement, whether administrators switched it on (always
 * {@code true} for the others).
 */
public record PolicyDocumentView(String id, String title, String content, String updatedAt, String consent,
                                 String consentLabel, boolean enabled) {

    /** The same document with another text and day: a version's (the public page's effective or upcoming text). */
    public PolicyDocumentView as(String text, String day) {
        return new PolicyDocumentView(id, title, text, day, consent, consentLabel, enabled);
    }

    public boolean written() {
        return !content.isBlank();
    }

    public boolean required() {
        return "REQUIRED".equals(consent);
    }

    public boolean optional() {
        return "OPTIONAL".equals(consent);
    }
}
