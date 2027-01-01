package com.javaboard.domain.maillog;

/**
 * What became of a request ({@code mail_request_logs.result}). {@link #SENDING} waits in the mail queue (a failed try
 * keeps it there with its failure until the last try), {@link #SENT} the mail server took it, {@link #BOUNCED} it took it
 * and the receiving side sent it back, {@link #FAILED} it will
 * not go out (the failure says why). {@link #LIMITED} and {@link #NO_MEMBER} never made a mail: a wait or daily limit
 * held it back, or no member matched (or the account may not recover by mail), which the pages never tell.
 */
public enum MailRequestResult {

    SENDING("보내는 중"),
    SENT("보냄"),
    BOUNCED("되돌아옴"),
    FAILED("보내지 못함"),
    LIMITED("한도로 안 보냄"),
    NO_MEMBER("맞는 회원 없음");

    private final String label;

    MailRequestResult(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
