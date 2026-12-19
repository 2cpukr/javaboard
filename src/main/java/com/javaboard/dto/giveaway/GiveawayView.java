package com.javaboard.dto.giveaway;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/**
 * A post's giveaway as its page shows it to one viewer. Nobody sees who applied, only how many; once drawn, the
 * winners' names.
 *
 * @param state      {@code UPCOMING}, {@code OPEN}, {@code DRAWING} (ended, being drawn), {@code DRAWN} or
 *                   {@code CANCELED}
 * @param costPoints what each winner pays ({@code 0}: free)
 * @param loserFee   what each other applicant pays, to the author
 */
public record GiveawayView(String method, String methodLabel, int winners, String startsAt, String endsAt,
                           String state, String stateLabel, long costPoints, long loserFee,
                           @Schema(description = "신청 조건(글자)") List<String> conditions,
                           @Schema(description = "신청한 사람 수") long applicants,
                           @Schema(description = "내가 신청했는지") boolean applied,
                           @Schema(description = "내가 당첨됐는지") boolean won,
                           boolean canApply, boolean canWithdraw, boolean canCancel,
                           @Schema(description = "당첨자(추첨 뒤)") List<Winner> winnerList) {

    public record Winner(String name, String key) {
    }

    public boolean open() {
        return "OPEN".equals(state);
    }

    public boolean drawn() {
        return "DRAWN".equals(state);
    }
}
