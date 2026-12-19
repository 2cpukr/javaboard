package com.javaboard.dto.poll;

import java.util.List;

/** A poll on the admin screens (투표 모아 보기): where it is, its period and state, and how many voted. */
public record PollAdminView(Long id, String board, String articleTitle, String link, String title, String startsAt,
                            String endsAt, boolean open, int maxChoices, long voters) {

    /** One choice with its votes, as on the poll's own admin page (anonymous: counts only). */
    public record Option(String label, long votes, int percent) {
    }

    /** A poll with its results. */
    public record Results(PollAdminView poll, String visibility, List<Option> options) {
    }
}
