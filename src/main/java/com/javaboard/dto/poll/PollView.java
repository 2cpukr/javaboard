package com.javaboard.dto.poll;

import java.util.List;

/**
 * A post's poll as its page shows it to one viewer. {@code options[].votes} and {@code percent} are filled only when
 * {@code resultsShown}; {@code mine} marks what the viewer chose even before results show.
 *
 * @param state       {@code UPCOMING}, {@code OPEN} or {@code CLOSED}
 * @param stateLine   until when it runs ("01-05 11:00까지"), from when, or that it is over
 * @param about       its period, how many to choose, that it is anonymous and final, and when the counts show, a line each
 * @param editLocked  only the end may change (members voted, or the time to change it is over)
 */
public record PollView(String title, String startsAt, String endsAt, String state, String stateLabel, String stateLine,
                       String about, int maxChoices, long voters, boolean resultsShown,
                       List<Option> options, boolean voted, boolean canVote, boolean canEdit, boolean editLocked,
                       boolean canClose, boolean canDelete) {

    public record Option(Long id, String label, Long votes, int percent, boolean mine) {
    }

    public boolean open() {
        return "OPEN".equals(state);
    }
}
