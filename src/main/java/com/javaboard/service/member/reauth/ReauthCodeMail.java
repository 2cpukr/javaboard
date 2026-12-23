package com.javaboard.service.member.reauth;

import com.javaboard.domain.maillog.MailRequestKind;
import com.javaboard.domain.maillog.MailRequestResult;
import com.javaboard.domain.member.User;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.mail.MailService;
import com.javaboard.service.member.MailRequestLog;
import com.javaboard.service.member.EmailTokens;
import com.javaboard.service.member.MemberMailSettings;
import com.javaboard.service.member.verification.MailTemplates;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Map;

/**
 * Mails the 본인 확인 code of {@link ReauthService} and records the request ({@link MailRequestLog}), also the ones a
 * limit refused (429 {@link ReauthService#CODE_DAILY} or {@link ReauthService#CODE_WAIT_MESSAGE}).
 */
@Component
class ReauthCodeMail {

    private final EmailTokens tokens;
    private final MailService mail;
    private final MailTemplates templates;
    private final MemberMailSettings mails;
    private final MailRequestLog requests;

    ReauthCodeMail(EmailTokens tokens, MailService mail, MailTemplates templates, MemberMailSettings mails,
                   MailRequestLog requests) {
        this.tokens = tokens;
        this.mail = mail;
        this.templates = templates;
        this.mails = mails;
        this.requests = requests;
    }

    boolean available() {
        return mail.available();
    }

    @Transactional(propagation = Propagation.MANDATORY)
    void send(User user, String email) {
        if (tokens.reachedToday(user, ReauthService.CODE_PURPOSE, mails.reauthLimit())) {
            refuse(user, email, ReauthService.CODE_DAILY);
        }
        var lifetime = mails.reauthLifetime();
        var code = tokens.issueCode(user, ReauthService.CODE_PURPOSE, email, lifetime, mails.resendWait(), mails.reauthLimit());
        if (code.isEmpty()) {
            refuse(user, email, ReauthService.CODE_WAIT_MESSAGE);
        }
        var text = templates.mail(MailTemplates.Kind.REAUTH, Map.of(MailTemplates.CODE, code.get(),
                MailTemplates.MINUTES, String.valueOf(lifetime.toMinutes())));
        mail.send(email, text.subject(), text.text(), Instant.now().plus(lifetime),
                requests.sending(MailRequestKind.REAUTH_CODE, user.getId(), email));
    }

    private void refuse(User user, String email, String message) {
        requests.refused(MailRequestKind.REAUTH_CODE, user.getId(), email, MailRequestResult.LIMITED);
        throw new BusinessException(HttpStatus.TOO_MANY_REQUESTS, message);
    }
}
