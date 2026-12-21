package com.javaboard.dto.policy;

import java.util.List;

/**
 * What the admin screen shows of a policy document beside its official text: the draft in the editor (the official
 * text while none is saved) and when it was saved, whether it differs from what is published or scheduled, the day the
 * official text took effect, the scheduled version and the earlier versions, newest first.
 */
public record PolicyAdminState(String id, String draft, String draftSavedAt, boolean pending, String officialSince,
                               Scheduled scheduled, List<Published> versions) {

    /** A version that takes effect on {@code effectiveDay} ({@code yyyy-MM-dd}, service time zone). */
    public record Scheduled(long id, String effectiveDay) {
    }

    /**
     * A version official from {@code from} until {@code until} ({@code null} for the current one); {@code id} is
     * {@code null} for the official text published before versions were kept, {@code publishedBy} empty when not
     * recorded.
     */
    public record Published(Long id, String from, String until, String publishedBy, int length) {

        public boolean current() {
            return until == null;
        }
    }
}
