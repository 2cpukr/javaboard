package com.javaboard.service.mail.bounce;

import com.javaboard.domain.mail.MailBounce;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Reads why a mail was refused from the receiving server's answer: its code (RFC 3463, e.g. 5.1.1) or the usual words.
 * What tells neither is {@link MailBounce#UNDELIVERABLE}, so a member is not told their address does not exist when it may.
 */
final class BounceReason {

    private static final Pattern FULL = Pattern.compile("\\b[45]\\.2\\.2\\b|over ?quota|quota (?:is )?exceeded|exceeded (?:\\w+ )?quota"
            + "|(?:mailbox|inbox) (?:is |was )?full|out of storage|insufficient (?:system )?storage");
    private static final Pattern NO_ADDRESS = Pattern.compile("\\b5\\.1\\.(?:1|2|3|10)\\b|user unknown|unknown (?:user|recipient|mailbox)"
            + "|no such (?:user|recipient|mailbox|address|person)|(?:does not|doesn't|not) exist|(?:user|mailbox|recipient|address) not found"
            + "|(?:invalid|unrecognized) (?:recipient|mailbox|address)|domain not found|nxdomain");

    private BounceReason() {
    }

    static MailBounce of(String answer) {
        var text = answer == null ? "" : answer.toLowerCase(Locale.ROOT);
        if (FULL.matcher(text).find()) {
            return MailBounce.MAILBOX_FULL;
        }
        return NO_ADDRESS.matcher(text).find() ? MailBounce.NO_ADDRESS : MailBounce.UNDELIVERABLE;
    }
}
