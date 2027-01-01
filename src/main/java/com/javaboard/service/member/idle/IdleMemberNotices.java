package com.javaboard.service.member.idle;

import com.javaboard.domain.maillog.MailRequestKind;
import com.javaboard.repository.member.IdleMemberRepository;
import com.javaboard.service.mail.MailService;
import com.javaboard.service.member.MailRequestLog;
import com.javaboard.service.member.verification.MailTemplates;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Map;

/**
 * Tells one idle member, once, that the account goes in {@link IdleMemberCleanup#NOTICE}. The wait runs from here
 * whether or not a mail can go out or arrives (사용자 결정 2027-01-01, as the terms say): personal data is not kept longer
 * because an address is dead.
 */
@Component
class IdleMemberNotices {

    private final IdleMemberRepository members;
    private final MailService mails;
    private final MailTemplates templates;
    private final MailRequestLog requests;
    private final DisplayTime displayTime;

    IdleMemberNotices(IdleMemberRepository members, MailService mails, MailTemplates templates, MailRequestLog requests,
                      DisplayTime displayTime) {
        this.members = members;
        this.mails = mails;
        this.templates = templates;
        this.requests = requests;
        this.displayTime = displayTime;
    }

    /** Whether a mail went to the queue. */
    @Transactional
    public boolean tell(Long memberId, Instant lastVisitBefore, boolean writer) {
        var now = Instant.now();
        if (members.markTold(memberId, lastVisitBefore, now.minus(IdleMemberCleanup.STALE), now) == 0) {
            return false;
        }
        var member = members.findTold(memberId);
        if (member.email() == null || !mails.available()) {
            return false;
        }
        var mail = templates.mail(writer ? MailTemplates.Kind.IDLE_WRITER : MailTemplates.Kind.IDLE, Map.of(
                MailTemplates.PURGE_DATE, displayTime.formatDate(now.plus(IdleMemberCleanup.NOTICE)),
                MailTemplates.LOGIN_LINK, mails.link("/login"),
                MailTemplates.POINTS, String.format("%,d", member.points())));
        mails.send(member.email(), mail.subject(), mail.text(), now.plus(IdleMemberCleanup.NOTICE),
                requests.sending(MailRequestKind.IDLE_NOTICE, memberId, member.email()));
        return true;
    }
}
