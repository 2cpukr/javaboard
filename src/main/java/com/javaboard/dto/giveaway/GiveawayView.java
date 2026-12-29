package com.javaboard.dto.giveaway;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/**
 * A post's giveaway as its page shows it to one viewer. Nobody sees who applied, only how many; once drawn, the
 * winners' names (a ladder: every entrant's name with the result they reached).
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
                           boolean canApply, boolean canWithdraw,
                           @Schema(description = "글쓴이가 지금 고칠 수 있는지") boolean canEdit, boolean canCancel,
                           @Schema(description = "당첨자(추첨 뒤)") List<Winner> winnerList,
                           @Schema(description = "사다리 타기(방법이 LADDER일 때만, 아니면 null)") LadderPanel ladder) {

    public record Winner(String name, String key) {
    }

    /**
     * A ladder: its results in lane order, and once drawn its rungs ("row:lane" joined by ";", lane = left of the
     * rung, {@code rows} rows) and every entrant's lane and result. Entrants are named only after the draw.
     */
    public record LadderPanel(List<String> results, int rows, String rungs, List<Lane> lanes) {

        public record Lane(int lane, int result, String name, String key, boolean mine) {
        }

        public boolean drawn() {
            return rungs != null;
        }

        /** The viewer's lane, or {@code null}. */
        public Lane myLane() {
            return lanes.stream().filter(Lane::mine).findFirst().orElse(null);
        }
    }

    public boolean open() {
        return "OPEN".equals(state);
    }

    public boolean drawn() {
        return "DRAWN".equals(state);
    }
}
