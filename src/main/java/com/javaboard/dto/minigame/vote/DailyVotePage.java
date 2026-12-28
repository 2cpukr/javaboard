package com.javaboard.dto.minigame.vote;

import com.javaboard.domain.minigame.vote.VoteChoice;

import java.util.List;

/**
 * What the daily vote page shows: today's vote, the coming candidates (most recommended first), past votes and the rules.
 * {@code reportPoints}: what a report costs the viewer, told before they send it.
 */
public record DailyVotePage(Today today, List<Row> candidates, List<Past> past, boolean morePast, List<String> rules,
                           int reportPoints) {

    /** The address's end for a page of the candidates. */
    public String link(int page) {
        return "?page=" + page;
    }

    /**
     * Today's vote. {@code mine}: what the viewer chose, {@code null} before (the result shows only after).
     * {@code author}: who put it up, {@code null} for a question of the stock.
     * {@code candidateId}: what a viewer may report, {@code null} when they may not (a question of the stock, their own).
     */
    public record Today(Long id, String day, String a, String b, int votesA, int votesB, VoteChoice mine, String author,
                        Long candidateId) {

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

    /** What is asked before a report is sent, {@code what} being "이 후보를" or "오늘의 한 표를". */
    public String askReport(String what) {
        return what + " 신고할까요?" + (reportPoints == 0 ? ""
                : " %,d점을 내고, 신고가 모여 내려가면 돌려받습니다.".formatted(reportPoints));
    }

    /** One candidate. {@code next}: it is hung tomorrow if nothing changes. */
    public record Row(Long id, int rank, String a, String b, int recommends, String author, boolean mine,
                      boolean recommended, boolean next) {
    }

    /** A past vote: the winner ({@code null} when even or nobody voted) and its share in percent ({@code null}: nobody voted); {@code author} as in {@link Today}. */
    public record Past(String day, String a, String b, VoteChoice winner, Integer percent, String author) {
    }
}
