package com.javaboard.service.member.verification;

import com.javaboard.domain.mail.MailBounce;

/** A mail to the member's present email came back, for a reason not known of that address yet. */
public record MemberMailBouncedEvent(Long userId, MailBounce bounce) {
}
