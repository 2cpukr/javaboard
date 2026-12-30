package com.javaboard.domain.point;

/**
 * Why points changed ({@code point_histories.ref_action}) and what the entry points at ({@code ref_type} with the
 * target's id in {@code ref_id}). A post's or comment's points taken back on deletion are a CANCEL entry with the
 * reason of the points they undo, so the entries of one reason and target always add up to what is still held.
 */
public enum PointReason {
    LOGIN("로그인", "MEMBER"),
    MESSAGE_SEND("쪽지 보내기", "MESSAGE"),
    ATTENDANCE("출석체크", "ATTENDANCE"),
    ARTICLE_WRITE("글쓰기", "ARTICLE"),
    ARTICLE_READ("글 읽기", "ARTICLE"),
    COMMENT_WRITE("댓글 쓰기", "COMMENT"),
    ARTICLE_DELETE("글 삭제", "ARTICLE"),
    COMMENT_DELETE("댓글 삭제", "COMMENT"),
    RECOMMENDED("추천 받기", "ARTICLE"),
    ADMIN_GRANT("관리자 지급", "ADMIN"),
    /** A Q&A question's reward held from its author (negative), changed while unanswered, back when deleted. */
    QNA_HOLD("Q&A 포인트 걸기", "ARTICLE"),
    /** A share of what a 중고장터 post took from its author, back when they end its trade. */
    MARKET_REFUND("중고장터 거래 끝내기", "ARTICLE"),
    /** A Q&A reward paid to the chosen answer's author (less the board's fee); target the question. */
    QNA_REWARD("Q&A 답변 채택", "ARTICLE"),
    /** A giveaway's winner pays its cost (target: the post). */
    GIVEAWAY_WIN("추첨 당첨", "ARTICLE"),
    /** A giveaway's applicant who did not win pays its fee (target: the post). */
    GIVEAWAY_FEE("추첨 신청(미당첨)", "ARTICLE"),
    /** A giveaway's author earns the fees of the applicants who did not win (target: the post). */
    GIVEAWAY_INCOME("추첨 신청 수수료", "ARTICLE"),
    /** A mini game's bet (negative) and what it paid back; target "game:date:round" (e.g. snail:2026-12-19:3). */
    MINIGAME("미니 게임", "MINIGAME"),
    /** The daily vote: voting, a candidate that was hung, having recommended it early; target "date:vote|pick|recommend"; reporting one, target "report:candidate". */
    DAILY_VOTE("A vs B", "DAILY_VOTE"),
    /** What the comment bot gave a post's author (target: the post), taken back when the author deletes it. */
    COMMENT_BOT("댓글 봇", "ARTICLE"),
    /** What a member pays to block another (target: the member they blocked). */
    BLOCK("회원 차단", "MEMBER"),
    /** A gift to another member, with its fee (negative; target: the receiver's id). */
    GIFT_SEND("포인트 선물", "MEMBER"),
    /** A gift from another member (target: the giver's id). */
    GIFT_RECEIVE("포인트 선물 받기", "MEMBER"),
    EXPIRE("유효기간 만료", "POINT");

    private final String label;
    private final String refType;

    PointReason(String label, String refType) {
        this.label = label;
        this.refType = refType;
    }

    public String label() {
        return label;
    }

    public String refType() {
        return refType;
    }

    /**
     * Whether a once-only change for it is for a day, not to come again once the day is over: its {@code point_once} rows
     * only tell on which days the member was here, and go with the history of those days ({@code PointRetention}).
     */
    public boolean daily() {
        return this == LOGIN || this == DAILY_VOTE;
    }

    /** The reason stored in a row, or empty for one this version does not know. */
    public static java.util.Optional<PointReason> of(String name) {
        for (var reason : values()) {
            if (reason.name().equals(name)) {
                return java.util.Optional.of(reason);
            }
        }
        return java.util.Optional.empty();
    }
}
