package com.javaboard.domain.maillog;

/** Which mail was asked for ({@code mail_request_logs.kind}). */
public enum MailRequestKind {

    VERIFY_EMAIL("이메일 인증"),
    REAUTH_CODE("본인 확인"),
    FIND_USERNAME("아이디 찾기"),
    PASSWORD_RESET("비밀번호 재설정"),
    /** Sent by an administrator ({@code SocialConnectMails}). */
    SOCIAL_CONNECT("SNS 연결"),
    /** Not asked for: the site tells a member who stopped coming ({@code IdleMemberCleanup}). */
    IDLE_NOTICE("정리 안내");

    private final String label;

    MailRequestKind(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
