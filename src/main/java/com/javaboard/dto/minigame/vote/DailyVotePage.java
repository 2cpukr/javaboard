package com.javaboard.dto.minigame.vote;

import com.javaboard.domain.minigame.vote.VoteChoice;

import java.util.List;

/** What the daily vote page shows: today's vote, the coming candidates (most recommended first), past votes and the rules. */
public record DailyVotePage(Today today, List<Row> candidates, List<Past> past, boolean morePast, List<String> rules) {

    /** The address's end for a page of the candidates. */
    public String link(int page) {
        return "?page=" + page;
    }

    /**
     * Today's vote. {@code mine}: what the viewer chose, {@code null} before (the result shows only after).
     * {@code candidateId}: what a viewer may report, {@code null} when they may not (a question of the stock, their own).
     */
    public record Today(Long id, String day, String a, String b, int votesA, int votesB, VoteChoice mine, Long candidateId) {

        public int total() {
            return votesA + votesB;
        }

        public int percentA() {
            return total() == 0 ? 0 : (int) Math.round(100.0 * votesA / total());
        }

        public int percentB() {
            return total() == 0 ? 0 : 100 - percentA();
        }
    }

    /** One candidate. {@code next}: it is hung tomorrow if nothing changes. */
    public record Row(Long id, int rank, String a, String b, int recommends, String author, boolean mine,
                      boolean recommended, boolean next) {
    }

    /** A past vote: the winner ({@code null} when even or nobody voted) and its share in percent ({@code null}: nobody voted). */
    public record Past(String day, String a, String b, VoteChoice winner, Integer percent) {
    }
}
