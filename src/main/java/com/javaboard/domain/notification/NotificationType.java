package com.javaboard.domain.notification;

/**
 * What a notification is about ({@code notifications.notification_type}, CHECK constraint in V18; a new type needs a
 * migration widening it). {@code target_id} is a message for {@link #MESSAGE}, a comment for {@link #COMMENT} and
 * {@link #COMMENT_REPLY}, the reply post for {@link #ARTICLE_REPLY}, and the point history entry for {@link #POINT}
 * (V29), whose actor is shown as "관리자" rather than by name, and the AI app's registration for {@link #AI_APP} (V63).
 */
public enum NotificationType {
    MESSAGE("쪽지", "님이 쪽지를 보냈습니다."),
    COMMENT("댓글", "님이 내 글에 댓글을 남겼습니다."),
    COMMENT_REPLY("답글", "님이 내 댓글에 답글을 남겼습니다."),
    ARTICLE_REPLY("답글", "님이 내 글에 답글을 썼습니다."),
    POINT("포인트", "관리자", "가 포인트를 조정했습니다."),
    /** The member allowed an AI app (MCP connector; target: the app's registration, summary: its name). */
    AI_APP("AI 앱", "새 AI 앱", "이 내 계정에 연결되었습니다. 내가 한 일이 아니면 마이페이지에서 연결을 끊고 비밀번호를 바꾸세요."),
    /** A site mailing the member chose to receive as a notification (target: the mailing; summary: its title). */
    MARKETING("소식", "사이트", "에서 소식을 보냈습니다."),
    /** The member won a giveaway (V77; target: the post, summary: its title, actor: its author). */
    GIVEAWAY("나눔", "님의 나눔에 당첨되었습니다."),
    /** The ladder the member joined was drawn (V79; target: the post, summary: its title, actor: its author). */
    LADDER("사다리", "님의 사다리 타기 결과가 나왔습니다.");

    private final String label;
    private final String actorLabel;
    private final String sentence;

    NotificationType(String label, String sentence) {
        this(label, null, sentence);
    }

    NotificationType(String label, String actorLabel, String sentence) {
        this.label = label;
        this.actorLabel = actorLabel;
        this.sentence = sentence;
    }

    /** Shown in place of the actor's name, or {@code null} to show the name. */
    public String actorLabel() {
        return actorLabel;
    }

    /** A short tag, e.g. "쪽지". */
    public String label() {
        return label;
    }

    /** What happened, after the actor's name, e.g. "님이 쪽지를 보냈습니다.". */
    public String sentence() {
        return sentence;
    }

    /** Opens in the message window rather than the page. */
    public boolean opensInMessageWindow() {
        return this == MESSAGE;
    }
}
