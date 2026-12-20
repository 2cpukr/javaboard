package com.javaboard.domain.notification;

/**
 * Ways a member is told about new notifications beyond the notifications page, each of which the member may switch
 * off ({@code notification_channel_settings}, CHECK constraint in V18, widened in V51). Browser web push is not
 * offered (user decision 2026-12-20).
 */
public enum NotificationChannel {
    LOGIN_ALERT("로그인하면 새 알림을 창으로 알려 주기", "로그인한 뒤 처음 여는 화면에 안 읽은 알림 수를 띄웁니다."),
    APP_PUSH("앱 푸시 알림 받기", "회원 앱에 로그인한 기기로 새 알림을 바로 보냅니다(V51).");

    private final String label;
    private final String description;

    NotificationChannel(String label, String description) {
        this.label = label;
        this.description = description;
    }

    public String label() { return label; }
    public String description() { return description; }
}
