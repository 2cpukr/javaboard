package com.javaboard.dto.minigame.vote;

import com.javaboard.domain.minigame.vote.VoteChoice;

import java.util.List;

/**
 * What the daily vote page shows: the vote of now, the coming candidates (most recommended first), past votes and the rules.
 * {@code administrator}: takes candidates down at once instead of reporting them.
 * {@code reportPoints}: what a report costs the viewer, told before they send it;
 * {@code photoMaxBytes}: how large a photo may be.
 * {@code reportDays}: within how many days the candidate must go for them to get it back.
 */
public record DailyVotePage(Today today, List<Row> candidates, List<Past> past, boolean morePast, List<String> rules,
                           boolean administrator, int reportPoints, int reportDays, long photoMaxBytes) {

    /** The address's end for a page of the candidates. */
    public String link(int page) {
        return "?page=" + page;
    }

    /**
     * The vote of now, with the days it hangs. {@code mine}: what the viewer chose, {@code null} before (the result shows only after).
     * {@code author}: who put it up, {@code null} for a question of the stock.
     * {@code candidateId}: what a viewer may report, {@code null} when they may not (a question of the stock, their own).
     */
    public record Today(Long id, String term, String a, String b, int votesA, int votesB, VoteChoice mine, String author,
                        Long candidateId, Photo photo) {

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

    /** The photo of a vote or candidate ({@code null} for none), with its own size. {@code pays}: its member got points for it. */
    public record Photo(Long id, int width, int height, boolean pays) {
    }

    /** What is asked before only the photo is taken down. */
    public String askPhoto(Photo photo) {
        return "사진만 내릴까요?" + (photo.pays() ? " 사진으로 받은 포인트는 회수됩니다." : "");
    }

    /** The word that is pressed. */
    public String report() {
        return administrator ? "내리기" : "신고";
    }

    /** What is asked before that is sent, for the vote of now or a coming candidate. */
    public String askReport(boolean hung) {
        if (administrator) {
            return hung ? "지금 걸린 vs를 내릴까요? 다른 질문으로 바뀝니다." : "이 후보를 내릴까요?";
        }
        return (hung ? "지금 걸린 vs를" : "이 후보를") + " 신고할까요?" + (reportPoints == 0 ? ""
                : " %,d점을 내고, %d일 안에 내려가면 돌려받습니다.".formatted(reportPoints, reportDays));
    }

    /** One candidate. {@code editable}: its member may still change it; {@code edits}: how often they did. {@code next}: it is hung tomorrow if nothing changes. */
    public record Row(Long id, int rank, String a, String b, int recommends, String author, boolean mine,
                      boolean recommended, boolean next, Photo photo, boolean editable, int edits) {
    }

    /** A past vote: the winner ({@code null} when even or nobody voted) and its share in percent ({@code null}: nobody voted); {@code author} as in {@link Today}. */
    public record Past(String day, String a, String b, VoteChoice winner, Integer percent, String author) {
    }
}
