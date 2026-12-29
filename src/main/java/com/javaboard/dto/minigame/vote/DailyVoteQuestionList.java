package com.javaboard.dto.minigame.vote;

import java.util.List;

/**
 * The kept questions of A vs B on the admin screen: those that wait, the next one first, and those used, the latest first.
 * {@code maxLength}: of one choice; {@code maxBytes}: of a photo.
 */
public record DailyVoteQuestionList(List<Row> waiting, List<Row> used, int days, int maxLength, long maxBytes) {

    /** {@code usedOn}: "12월 28일", with the year when it is another one; {@code null} while it waits. The ids of its photos, if any. */
    public record Row(Long id, String choiceA, String choiceB, String usedOn, Long photoA, Long photoB) {

        public String text() {
            return choiceA + " vs " + choiceB;
        }
    }

    /** For how long those that wait last when no candidate is hung in between: "약 1년 10개월", "21일". */
    public String lasts() {
        int total = waiting.size() * days;
        int months = total / 30;
        if (months < 2) {
            return total + "일";
        }
        int years = total / 365;
        int rest = total % 365 / 30;
        return "약 " + (total < 365 ? months + "개월" : years + "년" + (rest == 0 || rest == 12 ? "" : " " + rest + "개월"));
    }
}
