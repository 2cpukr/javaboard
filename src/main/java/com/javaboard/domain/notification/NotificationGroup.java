package com.javaboard.domain.notification;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;

/**
 * The kinds of notifications a member chooses between when they say what to be told about (user decision 2026-12-27):
 * a group is announced by the login alert and app push ({@link NotificationChannel}) or not. The notifications page
 * keeps every one of them whatever is chosen. Each {@link NotificationType} is in exactly one group.
 */
public enum NotificationGroup {
    COMMENTS("글과 댓글", "내 글의 댓글과 답글, 답변 채택, 비밀글이나 비밀 댓글로 바뀜", Announced.BY_CHOICE,
            NotificationType.COMMENT, NotificationType.COMMENT_REPLY, NotificationType.ARTICLE_REPLY, NotificationType.ANSWER_CHOSEN,
            NotificationType.POST_CLOSED, NotificationType.POST_REOPENED, NotificationType.COMMENT_CLOSED, NotificationType.COMMENT_REOPENED),
    MESSAGES("쪽지", "회원이나 사이트가 보낸 쪽지", Announced.BY_CHOICE, NotificationType.MESSAGE, NotificationType.SITE_MESSAGE),
    JOINED("참여한 일", "추첨 결과와 취소, 투표 마감, 거래 종료", Announced.BY_CHOICE,
            NotificationType.GIVEAWAY, NotificationType.LADDER, NotificationType.GIVEAWAY_CANCELED,
            NotificationType.POLL_CLOSED, NotificationType.TRADE_CLOSED),
    SITE_NEWS("사이트 소식", "공지, 소식, 안내", Announced.BY_CHOICE,
            NotificationType.NOTICE, NotificationType.MARKETING, NotificationType.MARKETING_CONSENT, NotificationType.MAIL_BOUNCED),
    /** Offered to members who manage a board. */
    BOARD_WORK("게시판 관리", "새 문의, 새 신고", Announced.BY_CHOICE, NotificationType.INQUIRY, NotificationType.REPORT),
    /** Tells the member that someone else may be using their account, so it cannot be switched off. */
    AI_APPS("AI 앱", "새 연결, 내 이름으로 쓴 글 (끌 수 없음)", Announced.ALWAYS, NotificationType.AI_APP, NotificationType.AI_WRITE),
    /** Only on the notifications page, like {@link #COLLECTIONS} (user decision 2026-12-27). */
    POINTS("포인트", "선물, 관리자의 조정", Announced.NEVER, NotificationType.POINT, NotificationType.POINT_GIFT),
    COLLECTIONS("사이트 모음", "내 글이 모음에 실림", Announced.NEVER,
            NotificationType.COLLECTION_PICKED, NotificationType.COLLECTION_TAKEDOWN);

    private enum Announced { BY_CHOICE, ALWAYS, NEVER }

    private final String label;
    private final String description;
    private final Announced announced;
    private final Set<NotificationType> types;

    NotificationGroup(String label, String description, Announced announced, NotificationType... types) {
        this.label = label;
        this.description = description;
        this.announced = announced;
        this.types = Set.of(types);
    }

    public String label() { return label; }
    public String description() { return description; }
    public Set<NotificationType> types() { return types; }

    /** The member may switch it on and off. */
    public boolean choosable() { return announced == Announced.BY_CHOICE; }

    /** It is never announced, so it is not among the choices. */
    public boolean silent() { return announced == Announced.NEVER; }

    public static NotificationGroup of(NotificationType type) {
        return Arrays.stream(values()).filter(group -> group.types.contains(type)).findFirst()
                .orElseThrow(() -> new IllegalStateException("No NotificationGroup has " + type));
    }

    /** The types announced to a member who switched {@code off} these groups. */
    public static Set<NotificationType> announcedTypes(Set<NotificationGroup> off) {
        var types = EnumSet.noneOf(NotificationType.class);
        Arrays.stream(values()).filter(group -> !group.silent() && !off.contains(group)).forEach(group -> types.addAll(group.types));
        return types;
    }
}
