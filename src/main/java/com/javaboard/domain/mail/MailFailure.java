package com.javaboard.domain.mail;

/**
 * Why a mail did not go out, as far as our own mail server's answer tells; the last three are why one that had gone
 * out came back ({@link MailBounce}), which only Resend and Brevo report. Only these words and the SMTP reply code are kept, never the server's reply text: it can hold
 * the address. A reply that tells no more than "refused" (quota, spam, policy: every server words them its own way) is
 * {@link #REJECTED} with its code. Read from an exception by {@code service/mail/MailFailures}.
 */
public enum MailFailure {

    CONNECT("접속 실패"),
    LOGIN("로그인 실패"),
    SENDER("보내는 주소 거절"),
    RECIPIENT("받는 주소 거절"),
    REJECTED("기타 거절"),
    OTHER("기타 오류"),
    EXPIRED("링크·코드 만료"),
    MAIL_OFF("메일 꺼짐"),
    NO_ADDRESS("없는 주소"),
    MAILBOX_FULL("메일함 가득 참"),
    UNDELIVERABLE("받지 못하는 주소");

    private final String label;

    MailFailure(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
