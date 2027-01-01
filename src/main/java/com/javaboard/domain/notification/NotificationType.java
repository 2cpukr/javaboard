package com.javaboard.domain.notification;

import java.util.EnumSet;
import java.util.Set;

/**
 * What a notification is about ({@code notifications.notification_type}, CHECK constraint in V18; a new type needs a
 * migration widening it). {@code target_id} is a message for {@link #MESSAGE}, a comment for {@link #COMMENT} and
 * {@link #COMMENT_REPLY}, the reply post for {@link #ARTICLE_REPLY}, and the point history entry for {@link #POINT}
 * (V29), whose actor is shown as "관리자" rather than by name, and the AI app's registration for {@link #AI_APP} (V63).
 * Kinds sent to a board's managers ({@link #INQUIRY}, {@link #REPORT}) name no actor.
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
    MARKETING("소식", Site.LABEL, "에서 소식을 보냈습니다."),
    /** The member won a giveaway (V77; target: the post, summary: its title, actor: its author). */
    GIVEAWAY("추첨", "님의 추첨에 당첨되었습니다."),
    /** The ladder the member joined was drawn (V79; target: the post, summary: its title, actor: its author). */
    LADDER("추첨", "님의 추첨 결과가 나왔습니다."),
    /** The giveaway the member applied for was called off (V192; target: the post, summary: its title, or that it is secret now). */
    GIVEAWAY_CANCELED("추첨", "신청한 추첨", "이 취소되었습니다."),
    /** The member's answer was chosen on a Q&A question (V93; target: the comment, actor: the question's author). */
    ANSWER_CHOSEN("채택", "님이 내 답변을 채택했습니다."),
    /**
     * A question (1:1 문의, 상담 문의) came to a board the member manages (V93; target: the post; who asked is not named), or
     * its author asked again after an answer (the summary says so).
     */
    INQUIRY("문의", "새 문의", "가 들어왔습니다."),
    /** A post or comment was reported on a board the member manages (V93; target: the report; the reporter is not named). */
    REPORT("신고", "새 신고", "가 들어왔습니다."),
    /** A poll the member made reached its end (V93; target: the post). */
    POLL_CLOSED("투표", "투표", "가 마감되었습니다. 결과를 확인하세요."),
    /** The site sent the member a message (V98; target: the message; actor: the site, shown with its name). */
    SITE_MESSAGE("쪽지", Site.LABEL, "에서 쪽지를 보냈습니다."),
    /** The two-yearly reminder of the marketing consent (V98; target: the member; summary: its title). */
    MARKETING_CONSENT("안내", Site.LABEL, "에서 보낸 안내입니다."),
    /** A notice (공지) the site sent to every member of its audience (V99; target: the mailing; summary: its title). */
    NOTICE("공지", Site.LABEL, "에서 공지를 보냈습니다."),
    /** Another member gave the member points (V113; target: the point history entry, actor: the giver). */
    POINT_GIFT("포인트", "님이 포인트를 선물했습니다."),
    /** The member's post was put in a 사이트 모음 (V129; target: the post, summary: the collection's title, named in the sentence). */
    COLLECTION_PICKED("모음", "내 글", "이 사이트 모음 \"{summary}\"에 실렸습니다. 원하지 않으면 글 화면에서 내리기를 요청할 수 있습니다."),
    /** An author took their post down from the site collection the member manages (V129; target: the post, actor: the author). */
    COLLECTION_TAKEDOWN("모음", "님이 글 내리기를 요청해 사이트 모음에서 글이 내려갔습니다."),
    /** A 중고장터 trade the member commented on ended (V158; target: the post, summary: 완료 or 미판매, actor: the seller). */
    TRADE_CLOSED("거래", "님이 거래를 마쳤습니다."),
    /** An AI app wrote for the member (V160; target: the post, summary: the app's name and what it wrote). */
    AI_WRITE("AI 앱", "AI 앱", "이 내 이름으로 글이나 댓글을 올렸습니다. 내가 시킨 일이 아니면 지우고 마이페이지에서 연결을 끊으세요."),
    /** The site's AI took the member's post for an advertisement and closed it as secret (V190; target: the post). */
    POST_CLOSED("안내", "내 글", "을 AI가 광고로 보고 비밀글로 바꿨습니다. AI의 평가라 틀릴 수 있으니, 광고가 아니면 글에서 알려 주세요."),
    /** A post closed that way was looked at and opened again (V190; target: the post). */
    POST_REOPENED("안내", "내 글", "을 관리자가 확인하고 다시 공개했습니다."),
    /** The site's AI took the member's comment for an advertisement and closed it as secret (V204; target: the comment). */
    COMMENT_CLOSED("안내", "내 댓글", "을 AI가 광고로 보고 비밀 댓글로 바꿨습니다. AI의 평가라 틀릴 수 있으니, 광고가 아니면 댓글에서 알려 주세요."),
    /** A comment closed that way was looked at and opened again (V204; target: the comment). */
    COMMENT_REOPENED("안내", "내 댓글", "을 관리자가 확인하고 다시 공개했습니다."),
    /** A mail to the member's email came back (V208; target: the member, summary: the {@code MailBounce} label, named in the sentence). */
    MAIL_BOUNCED("안내", "이메일", "로 보낸 메일이 되돌아왔습니다({summary}). 마이페이지에서 이메일 주소를 확인해 주세요.");

    /** The actor label of what the site sends, shown as the site's name (a holder: constants cannot read the enum's fields). */
    private static final class Site {
        static final String LABEL = "사이트";
    }

    private static final String SUMMARY = "{summary}";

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

    /** {@link #sentence()} with the notification's summary where the sentence names it. */
    public String sentence(String summary) {
        return namesSummary() ? sentence.replace(SUMMARY, summary == null ? "" : summary) : sentence;
    }

    /** The sentence names the summary, so it is not shown again below. */
    public boolean namesSummary() {
        return sentence.contains(SUMMARY);
    }

    /** Its summary is the start of the comment its actor wrote (covered for a member who blocked them). */
    public boolean quotesComment() {
        return quotingComments().contains(this);
    }

    /** The kinds that {@link #quotesComment() quote a comment} ({@code target_id}). */
    public static Set<NotificationType> quotingComments() {
        return EnumSet.of(COMMENT, COMMENT_REPLY);
    }

    /** The kinds about a comment ({@code target_id}), which is seen on its post's page. */
    public static Set<NotificationType> aboutComments() {
        return EnumSet.of(COMMENT, COMMENT_REPLY, ANSWER_CHOSEN, COMMENT_CLOSED, COMMENT_REOPENED);
    }

    /** Opens in the message window rather than the page. */
    public boolean opensInMessageWindow() {
        return this == MESSAGE || this == SITE_MESSAGE;
    }

    /** Sent by the site, so its actor is shown as the site's name. */
    public boolean fromSite() {
        return Site.LABEL.equals(actorLabel);
    }

    /** The kind for a site mailing: a notice or marketing. */
    public static NotificationType ofMailing(boolean notice) {
        return notice ? NOTICE : MARKETING;
    }

    /** The kind for a new message: from a member or from the site. */
    public static NotificationType ofMessage(boolean fromSite) {
        return fromSite ? SITE_MESSAGE : MESSAGE;
    }
}
