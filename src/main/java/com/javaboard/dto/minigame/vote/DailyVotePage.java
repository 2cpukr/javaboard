package com.javaboard.dto.minigame.vote;

import com.javaboard.domain.minigame.vote.VoteChoice;

import java.util.List;

/**
 * What the daily vote page shows: the vote of now, the coming candidates (most recommended first), or those that were {@code missed}, past votes and the rules.
 * {@code administrator}: takes candidates down and closes them at once instead of reporting them.
 * {@code reportPoints}: what a report costs the viewer, told before they send it;
 * {@code photoMaxBytes}: how large a photo may be.
 * {@code reportDays}: within how many days the candidate must go for them to get it back.
 */
public record DailyVotePage(Today today, List<Row> candidates, List<Past> past, boolean morePast, List<String> rules,
                           boolean administrator, int reportPoints, int reportDays, long photoMaxBytes, boolean missed) {

    /** The address's end for a page of the candidates. */
    public String link(int page) {
        return (missed ? "?missed=true&page=" : "?page=") + page;
    }

    /**
     * The vote of now, with the days it hangs. {@code mine}: what the viewer chose, {@code null} before (the result shows only after).
     * {@code author}: who put it up, {@code null} for a question of the stock.
     * {@code candidateId}: what a viewer may report or an administrator handle, {@code null} when they may not (a question of the stock, their own).
     * {@code closed}: closed as secret; {@code a} and all else about it is {@code null} or 0 for who may not see it.
     */
    public record Today(Long id, String term, String a, String b, int votesA, int votesB, VoteChoice mine, String author,
                        Long candidateId, List<Photo> photos, boolean closed) {

        /** Nobody votes any more, or the viewer has. */
        public boolean done() {
            return mine != null || closed;
        }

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

    /** The photo of one side of a vote or candidate, with its own size. {@code pays}: its member put it up and got points for having one. */
    public record Photo(Long id, VoteChoice side, int width, int height, boolean pays) {
    }

    /** The photo of that side ("A" or "B"), {@code null} for none. */
    public Photo on(List<Photo> photos, String side) {
        return photos.stream().filter(photo -> photo.side().name().equals(side)).findFirst().orElse(null);
    }

    /** What a photo shows: its side. */
    public static String words(Photo photo, String a, String b) {
        return (photo.side() == VoteChoice.A ? a : b) + " 사진";
    }

    /**
     * What is being changed in place: the waiting {@code candidate}, or the {@code vote} of now (the other {@code null}). {@code words}: also its
     * words, by its member; an administrator changes only the photos.
     */
    public record Editing(Long candidate, Long vote, boolean words) {

        public boolean hung() {
            return candidate == null;
        }
    }

    /** Whether what {@code editing} names is on this page and may still be changed. */
    public boolean shows(Editing editing) {
        return editing.hung() ? today.id().equals(editing.vote()) && !today.closed()
                : !missed && candidates.stream().anyMatch(row -> row.id().equals(editing.candidate()) && !row.closed());
    }

    /** The word that is pressed. */
    public String report() {
        return administrator ? "삭제" : "신고";
    }

    /** What is asked before that is sent, for the vote of now or a coming candidate. */
    public String askReport(boolean hung) {
        if (administrator) {
            return hung ? "지금 걸린 vs를 삭제할까요? 다른 질문으로 바뀝니다." : "이 vs를 삭제할까요?";
        }
        return (hung ? "지금 걸린 vs를" : "이 vs를") + " 신고할까요?" + (reportPoints == 0 ? ""
                : " %,d점을 냅니다. %d일 안에 삭제되지 않으면 돌려받지 못합니다.".formatted(reportPoints, reportDays));
    }

    /** What is asked before one is closed. */
    public String askClose() {
        return "비밀로 닫을까요? 올린 회원과 관리자만 보게 됩니다.";
    }

    /** One candidate. {@code rank}: 0 for a closed one. {@code day}: when a missed one was put up, {@code null} while it waits. {@code editable}: its member may still change it; {@code edits}: how often they did. {@code next}: it is hung tomorrow if nothing changes. */
    public record Row(Long id, int rank, String a, String b, int recommends, String author, boolean mine,
                      boolean recommended, boolean next, List<Photo> photos, boolean editable, int edits, boolean closed,
                      String day) {
    }

    /** A past vote: the winner ({@code null} when even or nobody voted) and its share in percent ({@code null}: nobody voted); {@code author} as in {@link Today}.
     * {@code closed}: closed as secret, {@code a} and the rest {@code null} for who may not see it; {@code candidateId}: for an administrator to open it again. */
    public record Past(String day, String a, String b, VoteChoice winner, Integer percent, String author, boolean closed,
                       Long candidateId) {
    }
}
