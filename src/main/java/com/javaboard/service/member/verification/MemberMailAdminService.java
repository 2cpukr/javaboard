package com.javaboard.service.member.verification;

import com.javaboard.dto.mail.EmailVerificationRequest;
import com.javaboard.dto.mail.MailSettingsView;
import com.javaboard.dto.mail.MailTemplateRequest;
import com.javaboard.dto.mail.MailTemplateView;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.mail.MailAdminService;
import com.javaboard.service.mail.MailSecurity;
import com.javaboard.service.mail.MailService;
import com.javaboard.service.mail.MailSettings;
import com.javaboard.service.member.EmailTokens;
import com.javaboard.service.settings.SettingChanges;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;

/**
 * The members' part of the 메일 설정 screen ({@link MailAdminService#MENU}): the screen's view (the server next to
 * email verification with today's sends and the members' other mails), email verification with its mail template,
 * and the other mails' subjects and texts. Settings are saved through {@link SettingChanges} (audited by key, never
 * the value). The server and the test mail are {@link MailAdminService}.
 */
@Service
public class MemberMailAdminService {

    private final MailSettings settings;
    private final EmailVerificationSettings verification;
    private final MailTemplates templates;
    private final SettingChanges changes;
    private final MailService mailService;
    private final EmailTokens tokens;

    public MemberMailAdminService(MailSettings settings, EmailVerificationSettings verification, MailTemplates templates,
                                  SettingChanges changes, MailService mailService, EmailTokens tokens) {
        this.settings = settings;
        this.verification = verification;
        this.templates = templates;
        this.changes = changes;
        this.mailService = mailService;
        this.tokens = tokens;
    }

    @Transactional(readOnly = true)
    public MailSettingsView view() {
        return new MailSettingsView(settings.savedHost(), settings.savedPort(), settings.savedUsername(),
                settings.savedSecurity().map(Enum::name).orElse(""), settings.savedFrom(), settings.savedSiteUrl(),
                settings.hasPassword(), settings.configured(), Arrays.asList(MailSecurity.values()),
                verification.enabled(), verification.hours(), verification.dailyLimit(), verification.subject(),
                verification.body(), tokens.issuedToday(), Arrays.stream(MailTemplates.Kind.values())
                .map(kind -> new MailTemplateView(kind.id(), kind.label(), templates.subject(kind), templates.body(kind),
                        kind.placeholders(), kind.required())).toList());
    }

    @Transactional
    public void updateVerification(EmailVerificationRequest request) {
        if (request.hours() < EmailVerificationSettings.MIN_HOURS || request.hours() > EmailVerificationSettings.MAX_HOURS) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "hours", EmailVerificationSettings.INVALID_HOURS);
        }
        if (request.dailyLimit() < 0 || request.dailyLimit() > EmailVerificationSettings.MAX_DAILY_LIMIT) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "dailyLimit", EmailVerificationSettings.INVALID_DAILY_LIMIT);
        }
        var subject = EmailVerificationSettings.subject(request.subject())
                .orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, "subject", EmailVerificationSettings.INVALID_SUBJECT));
        var body = EmailVerificationSettings.body(request.body())
                .orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, "body", EmailVerificationSettings.INVALID_BODY));
        if (request.enabled() && !mailService.available()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "enabled", MailAdminService.MAIL_NEEDED);
        }
        changes.saveIfChanged(EmailVerificationSettings.HOURS_KEY, String.valueOf(verification.hours()),
                String.valueOf(request.hours()));
        changes.saveIfChanged(EmailVerificationSettings.DAILY_LIMIT_KEY, String.valueOf(verification.dailyLimit()),
                String.valueOf(request.dailyLimit()));
        changes.saveIfChanged(EmailVerificationSettings.SUBJECT_KEY, verification.subject(), subject);
        changes.saveIfChanged(EmailVerificationSettings.BODY_KEY, verification.body(), body);
        changes.saveIfChanged(EmailVerificationSettings.ENABLED_KEY, String.valueOf(verification.enabled()),
                String.valueOf(request.enabled()));
    }

    /**
     * The subject and text of one of the members' other mails; 404 for an unknown mail, 400 on the field of a subject
     * that is not one line of 150 characters at most or a text without the mail's required placeholder.
     */
    @Transactional
    public void updateTemplate(String id, MailTemplateRequest request) {
        var kind = MailTemplates.Kind.byId(id)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "없는 메일입니다."));
        var subject = EmailVerificationSettings.subject(request.subject())
                .orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, "subject",
                        EmailVerificationSettings.INVALID_SUBJECT));
        var body = kind.body(request.body())
                .orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, "body", kind.invalidBody()));
        changes.saveIfChanged(kind.subjectKey(), templates.subject(kind), subject);
        changes.saveIfChanged(kind.bodyKey(), templates.body(kind), body);
    }
}
