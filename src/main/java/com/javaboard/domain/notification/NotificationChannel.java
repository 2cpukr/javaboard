package com.javaboard.domain.notification;

/**
 * Ways a member is told about new notifications beyond the notifications page, each of which the member may switch
 * off ({@code notification_channel_settings}, CHECK constraint in V18, widened in V51). Browser web push is not
 * offered (user decision 2026-12-20). What they are told about is {@link NotificationGroup}.
 */
public enum NotificationChannel {
    LOGIN_ALERT("로그인 창으로", "로그인한 뒤 처음 여는 화면에 띄웁니다."),
    APP_PUSH("앱 푸시로", "앱에 로그인한 폰으로 바로 보냅니다.");

    private final String label;
    private final String description;

    NotificationChannel(String label, String description) {
        this.label = label;
        this.description = description;
    }

    public String label() { return label; }
    public String description() { return description; }
}
