package com.javaboard.dto.giveaway;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/**
 * A post's giveaway as its page shows it to one viewer. Nobody sees who applied to a random one, only how many; once
 * drawn, the winners' names. First come, who applied is seen at once, in order (user decision 2026-12-30). A ladder shows
 * who starts where from the moment they apply, and once drawn the result each reached.
 *
 * @param state      {@code UPCOMING}, {@code OPEN}, {@code DRAWING} (ended, being drawn), {@code DRAWN} or
 *                   {@code CANCELED}
 * @param costPoints what each winner pays ({@code 0}: free, or the site does not use points)
 * @param loserFee   what each other applicant pays, to the author
 */
public record GiveawayView(String method, String methodLabel, int winners, String startsAt, String endsAt,
                           String state, String stateLabel, long costPoints, long loserFee,
                           @Schema(description = "신청 조건(글자)") List<String> conditions,
                           @Schema(description = "신청 조건마다, 신청할 수 있는 회원에게는 채웠는지도") List<Condition> checks,
                           @Schema(description = "신청한 사람 수") long applicants,
                           @Schema(description = "내가 신청했는지") boolean applied,
                           @Schema(description = "내가 당첨됐는지") boolean won,
                           boolean canApply, boolean canWithdraw,
                           @Schema(description = "글쓴이가 지금 고칠 수 있는지") boolean canEdit, boolean canCancel,
                           @Schema(description = "당첨자(추첨 뒤)") List<Winner> winnerList,
                           @Schema(description = "선착순에 신청한 회원, 신청한 순서대로(다른 방식이면 null)") List<Place> places,
                           @Schema(description = "사다리(방식이 LADDER일 때만, 아니면 null)") LadderPanel ladder) {

    /**
     * One condition as the post names it.
     *
     * @param need how much it asks for ("30일 이상")
     * @param met  whether the viewer meets it, {@code null} when they could not apply anyway (visitor, author, ended)
     * @param mine how much the viewer has ("3개"), {@code null} with {@code met}
     */
    public record Condition(String label, String need, Boolean met, String mine) {

        public String text() {
            return label + " " + need;
        }
    }

    /** The places, and winners, seen without opening the rest. */
    private static final int PLACES_SHOWN = 20;

    /**
     * A first come place taken, in the order they applied.
     *
     * @param icon the member's nickname icon ({@code MemberDisplayNames.Author}), here and below; {@code null} for none
     */
    public record Place(String name, String key, String icon, boolean mine) {
    }

    public record Winner(String name, String key, String icon) {
    }

    /**
     * A ladder: its results in lane order, and once drawn its rungs ("row:lane" joined by ";", lane = left of the
     * rung, {@code rows} rows) and every entrant's lane and result.
     *
     * @param seats the lanes taken, by whom; the others are free
     */
    public record LadderPanel(List<String> results, int rows, String rungs, List<Lane> lanes, List<Seat> seats) {

        public record Seat(int lane, String name, String key, String icon, boolean mine) {
        }

        public record Lane(int lane, int result, String name, String key, String icon, boolean mine) {
        }

        public boolean drawn() {
            return rungs != null;
        }

        /** Who starts from a lane, or {@code null} while it is free. */
        public Seat seat(int lane) {
            return seats.stream().filter(seat -> seat.lane() == lane).findFirst().orElse(null);
        }

        /** Whether a result is a miss ("꽝"). */
        public boolean misses(int result) {
            return GiveawayForm.MISS.equals(results.get(result));
        }

        /** The viewer's lane, or {@code null}. */
        public Lane myLane() {
            return lanes.stream().filter(Lane::mine).findFirst().orElse(null);
        }
    }

    /** Whether the viewer could apply but for a condition they do not meet yet. */
    @Schema(description = "조건이 모자라 신청할 수 없는지")
    public boolean isShort() {
        return checks.stream().anyMatch(check -> Boolean.FALSE.equals(check.met()));
    }

    /** Who has a first come place (0-based), or {@code null} while it is free. */
    public Place place(int index) {
        return index < places.size() ? places.get(index) : null;
    }

    /** How many first come places are seen at first, the rest being folded. */
    public int placesShown() {
        return Math.min(winners, PLACES_SHOWN);
    }

    /** The winners seen at first. */
    public List<Winner> firstWinners() {
        return winnerList.subList(0, Math.min(winnerList.size(), PLACES_SHOWN));
    }

    /** The winners folded under them. */
    public List<Winner> otherWinners() {
        return winnerList.subList(firstWinners().size(), winnerList.size());
    }

    /** What applying costs and when, or {@code null} when it is free. */
    @Schema(description = "차감 포인트를 언제 얼마나 내는지(글자, 없으면 null)")
    public String getCostText() {
        if (costPoints == 0) {
            return null;
        }
        return places != null ? "신청할 때 " + costPoints + "점"
                : "당첨되면 " + costPoints + "점" + (loserFee > 0 ? ", 안 되면 " + loserFee + "점" : "");
    }

    /** What the box asks before applying, or {@code null} when it asks nothing. */
    @Schema(description = "신청하기 전에 물어볼 말(없으면 null)")
    public String getConfirmation() {
        if (places != null) {
            return "신청할까요? 닉네임이 바로 보입니다."
                    + (costPoints > 0 ? " " + costPoints + "점이 바로 빠지고, 신청을 취소하면 돌려받습니다." : "");
        }
        return costPoints == 0 ? null : "추첨에 신청할까요? " + getCostText() + "이 빠집니다.";
    }

    public boolean open() {
        return "OPEN".equals(state);
    }

    public boolean drawn() {
        return "DRAWN".equals(state);
    }
}
