package com.javaboard.service.mail.bounce;

import com.javaboard.domain.mail.MailBounce;

/** A mail the site had sent to {@code email} came back, as the mail service reports; told in the transaction that records it. */
public record MailBouncedEvent(String email, MailBounce bounce) {

    /** Without the address, which must not reach a log. */
    @Override
    public String toString() {
        return "MailBouncedEvent[" + bounce + "]";
    }
}
