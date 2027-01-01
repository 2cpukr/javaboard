package com.javaboard.domain.mail;

/**
 * Why a mail that had gone out came back ({@code user_profiles.email_bounce}), read from what the mail service reports
 * ({@code service/mail/bounce}). Only these words are kept, never the receiving server's text: it can hold the address.
 */
public enum MailBounce {

    /** The receiving server knows no such address. */
    NO_ADDRESS("없는 주소", "없는 메일 주소입니다. 주소를 확인해 주세요.", MailFailure.NO_ADDRESS),
    MAILBOX_FULL("메일함 가득 참", "메일함이 가득 차 인증 메일을 받지 못했습니다.", MailFailure.MAILBOX_FULL),
    /** Refused for another reason, or one the server did not tell. */
    UNDELIVERABLE("받지 못하는 주소", "메일을 받지 못하는 주소입니다. 다른 주소를 써 주세요.", MailFailure.UNDELIVERABLE);

    private final String label;
    private final String notice;
    private final MailFailure failure;

    MailBounce(String label, String notice, MailFailure failure) {
        this.label = label;
        this.notice = notice;
        this.failure = failure;
    }

    /** For administrators. */
    public String label() {
        return label;
    }

    /** What the member whose verification mail came back reads. */
    public String notice() {
        return notice;
    }

    /** The same on the record of the mail's request. */
    public MailFailure failure() {
        return failure;
    }
}
