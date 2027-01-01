package com.javaboard.service.member.verification;

import com.javaboard.dto.mail.EmailVerificationRequest;
import com.javaboard.dto.mail.MailServiceView;
import com.javaboard.dto.mail.MailSettingsView;
import com.javaboard.dto.mail.MailTemplateRequest;
import com.javaboard.dto.mail.MailTemplateView;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.common.Placeholders;
import com.javaboard.service.mail.MailAdminService;
import com.javaboard.service.mail.MailSecurity;
import com.javaboard.service.mail.MailService;
import com.javaboard.service.mail.MailKeys;
import com.javaboard.service.mail.MailProvider;
import com.javaboard.service.mail.MailRoutes;
import com.javaboard.service.mail.MailSettings;
import com.javaboard.service.mail.MailUsage;
import com.javaboard.service.mail.bounce.MailBounces;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.member.EmailTokens;
import com.javaboard.service.settings.SettingChanges;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.List;

/**
 * The members' part of the 메일 설정 screen ({@link MailAdminService#MENU}): the screen's view (the services and servers next to
 * email verification with today's sends and the members' other mails), email verification with its mail template,
 * and the other mails' subjects and texts. Settings are saved through {@link SettingChanges} (audited by key, never
 * the value). The server and the test mail are {@link MailAdminService}.
 */
@Service
public class MemberMailAdminService {

    private final MailRoutes routes;
    private final MailKeys keys;
    private final MailUsage usage;
    private final MailSettings settings;
    private final EmailVerificationSettings verification;
    private final MailTemplates templates;
    private final SettingChanges changes;
    private final MailService mailService;
    private final EmailTokens tokens;

    public MemberMailAdminService(MailRoutes routes, MailKeys keys, MailUsage usage, MailSettings settings, EmailVerificationSettings verification, MailTemplates templates,
                                  SettingChanges changes, MailService mailService, EmailTokens tokens) {
        this.routes = routes;
        this.keys = keys;
        this.usage = usage;
        this.settings = settings;
        this.verification = verification;
        this.templates = templates;
        this.changes = changes;
        this.mailService = mailService;
        this.tokens = tokens;
    }

    @Transactional(readOnly = true)
    public MailSettingsView view() {
        return new MailSettingsView(routes.first().id(), routes.second().map(MailProvider::id).orElse(MailRoutes.NONE),
                MailRoutes.choices(), MailRoutes.secondChoices(), routes.chosen().stream()
                .map(provider -> new SiteSettingDefinition.Choice(provider.id(), provider.label())).toList(),
                MailProvider.services().stream().map(this::service).toList(), settings.savedHost(), settings.savedPort(), settings.savedUsername(),
                settings.savedSecurity().map(Enum::name).orElse(""), settings.savedFrom(), settings.savedSiteUrl(),
                keys.sends(MailProvider.OTHER), routes.available(), Arrays.asList(MailSecurity.values()),
                verification.enabled(), verification.hours(), verification.subject(),
                verification.body(), tokens.issuedToday(), Arrays.stream(MailTemplates.Kind.values())
                .map(kind -> new MailTemplateView(kind.id(), kind.label(), templates.subject(kind), templates.body(kind),
                        kind.placeholders(), kind.required())).toList());
    }

    private MailServiceView service(MailProvider provider) {
        var site = settings.siteUrl();
        return new MailServiceView(provider.id(), provider.label(), routes.chosen().contains(provider), keys.sends(provider),
                routes.dailyLimit(provider), usage.sentToday(provider), keys.hearsBounces(provider),
                site.isEmpty() ? "" : site + MailBounces.PATH + provider.id());
    }

    @Transactional
    public void updateVerification(EmailVerificationRequest request) {
        var hours = hours(request.hours());
        var subject = verificationSubject(request.subject());
        var body = verificationBody(request.body());
        if (request.enabled() && !mailService.available()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "enabled", MailAdminService.MAIL_NEEDED);
        }
        changes.saveIfChanged(EmailVerificationSettings.HOURS_KEY, String.valueOf(verification.hours()),
                String.valueOf(hours));
        changes.saveIfChanged(EmailVerificationSettings.SUBJECT_KEY, verification.subject(), subject);
        changes.saveIfChanged(EmailVerificationSettings.BODY_KEY, verification.body(), body);
        changes.saveIfChanged(EmailVerificationSettings.ENABLED_KEY, String.valueOf(verification.enabled()),
                String.valueOf(request.enabled()));
    }

    /**
     * The subject and text of one of the members' other mails; 404 for an unknown mail, 400 on the field of a subject
     * that is not one line of 150 characters at most or a text without the mail's required placeholder, and of either
     * with a word in braces that is none of the mail's.
     */
    @Transactional
    public void updateTemplate(String id, MailTemplateRequest request) {
        var kind = kind(id);
        var subject = subject(kind, request.subject());
        var body = body(kind, request.body());
        changes.saveIfChanged(kind.subjectKey(), templates.subject(kind), subject);
        changes.saveIfChanged(kind.bodyKey(), templates.body(kind), body);
    }

    /** The mail with this id, 404 for an unknown one. */
    static MailTemplates.Kind kind(String id) {
        return MailTemplates.Kind.byId(id)
                .orElseThrow(() -> new BusinessException(HttpStatus.NOT_FOUND, "없는 메일입니다."));
    }

    /** The fields of a mail as they may be saved, 400 on the field otherwise. */
    static String subject(MailTemplates.Kind kind, String value) {
        return subject(value, kind.placeholders());
    }

    static String verificationSubject(String value) {
        return subject(value, EmailVerificationSettings.PLACEHOLDERS);
    }

    private static String subject(String value, List<String> usable) {
        return Placeholders.requireKnown("subject", EmailVerificationSettings.subject(value).orElseThrow(() ->
                new BusinessException(HttpStatus.BAD_REQUEST, "subject", EmailVerificationSettings.INVALID_SUBJECT)), usable);
    }

    static String body(MailTemplates.Kind kind, String value) {
        return Placeholders.requireKnown("body", kind.body(value).orElseThrow(() ->
                new BusinessException(HttpStatus.BAD_REQUEST, "body", kind.invalidBody())), kind.placeholders());
    }

    static String verificationBody(String value) {
        return Placeholders.requireKnown("body", EmailVerificationSettings.body(value).orElseThrow(() ->
                new BusinessException(HttpStatus.BAD_REQUEST, "body", EmailVerificationSettings.INVALID_BODY)),
                EmailVerificationSettings.PLACEHOLDERS);
    }

    static int hours(int value) {
        if (value < EmailVerificationSettings.MIN_HOURS || value > EmailVerificationSettings.MAX_HOURS) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "hours", EmailVerificationSettings.INVALID_HOURS);
        }
        return value;
    }
}
