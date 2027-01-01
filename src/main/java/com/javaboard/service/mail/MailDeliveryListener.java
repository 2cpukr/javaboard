package com.javaboard.service.mail;

import com.javaboard.domain.mail.MailFailure;

/**
 * Told what became of a mail queued with a {@link MailTrack} ({@link MailService#send(String, String, String,
 * java.time.Instant, MailTrack)}), in the sending thread after the mail server answered. A new listener is a new bean.
 * A listener must not throw: the mail was handed over (or not) whatever it does.
 */
public interface MailDeliveryListener {

    /** The mail server took the mail. */
    void sent(MailTrack track);

    /** This try failed; the mail is tried again later. {@code replyCode} is the server's SMTP reply code, if it gave one. */
    void failed(MailTrack track, MailFailure failure, Integer replyCode);

    /** The mail to {@code to} will not go out: given up after the last try ({@code failure} null: the last try's), expired, or mail is off. */
    void gaveUp(MailTrack track, String to, MailFailure failure);
}
