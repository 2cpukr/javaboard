package com.javaboard.service.mail;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.dto.mail.EmailVerificationRequest;
import com.javaboard.dto.mail.MailServerRequest;
import com.javaboard.dto.mail.MailSettingsView;
import com.javaboard.dto.mail.MailTemplateRequest;
import com.javaboard.dto.mail.MailTemplateView;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.member.EmailTokens;
import com.javaboard.service.member.verification.EmailVerificationSettings;
import com.javaboard.service.member.verification.MailTemplates;
import com.javaboard.service.settings.SettingChanges;
import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;
import org.springframework.http.HttpStatus;
import org.springframework.mail.MailException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicReference;

/**
 * The 메일 설정 screen (menu {@value #MENU}, super administrators only, since the server address decides where the
 * site connects): the SMTP server (the password stays in the environment), a test mail that waits for the server and
 * says what went wrong, and email verification with its mail template. Settings are saved through
 * {@link SettingChanges} (audited by key, never the value); a test mail is audited as {@code MAIL_TEST} without the
 * address and may be sent once every {@value #TEST_GAP_SECONDS} seconds.
 */
@Service
public class MailAdminService {

    public static final String MENU = "mail";
    static final int TEST_GAP_SECONDS = 10;
    public static final String MAIL_NEEDED = "메일 서버(서버 주소·보내는 주소·사이트 주소)를 먼저 설정하세요.";
    public static final String INVALID_TO = "받을 이메일 주소를 다시 입력하세요.";
    public static final String TEST_WAIT = "테스트 메일은 " + TEST_GAP_SECONDS + "초에 한 번 보낼 수 있습니다.";
    static final String TEST_SUBJECT = "테스트 메일";
    static final String TEST_TEXT = "메일 설정에서 보낸 테스트 메일입니다. 이 메일이 보이면 메일 발송이 동작합니다.";

    private final MailSettings settings;
    private final EmailVerificationSettings verification;
    private final MailTemplates templates;
    private final SettingChanges changes;
    private final MailService mailService;
    private final EmailTokens tokens;
    private final AuditRecorder auditRecorder;
    private final AtomicReference<Instant> lastTest = new AtomicReference<>(Instant.EPOCH);

    public MailAdminService(MailSettings settings, EmailVerificationSettings verification, MailTemplates templates,
                            SettingChanges changes, MailService mailService, EmailTokens tokens,
                            AuditRecorder auditRecorder) {
        this.templates = templates;
        this.settings = settings;
        this.verification = verification;
        this.changes = changes;
        this.mailService = mailService;
        this.tokens = tokens;
        this.auditRecorder = auditRecorder;
    }

    @Transactional(readOnly = true)
    public MailSettingsView view() {
        return new MailSettingsView(settings.savedHost(), settings.savedPort(), settings.savedUsername(),
                settings.savedSecurity().map(Enum::name).orElse(""), settings.savedFrom(), settings.savedSiteUrl(),
                settings.environment(), settings.configured(), Arrays.asList(MailSecurity.values()),
                verification.enabled(), verification.hours(), verification.dailyLimit(), verification.subject(),
                verification.body(), tokens.issuedToday(), Arrays.stream(MailTemplates.Kind.values())
                .map(kind -> new MailTemplateView(kind.id(), kind.label(), templates.subject(kind), templates.body(kind),
                        kind.placeholders(), kind.required())).toList());
    }

    @Transactional
    public void updateServer(MailServerRequest request) {
        var host = MailSettings.host(request.host())
                .orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, "host", MailSettings.INVALID_HOST));
        if (request.port() < 0 || request.port() > 65535) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "port", MailSettings.INVALID_PORT);
        }
        var username = MailSettings.username(request.username())
                .orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, "username", MailSettings.INVALID_USERNAME));
        var security = MailSettings.security(request.security()).map(Enum::name).orElse("");
        if (security.isEmpty() && !request.security().isBlank()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "security", "연결 보안을 다시 고르세요.");
        }
        var from = request.from().isBlank() ? "" : MailSettings.sender(request.from());
        if (from == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "from", MailSettings.INVALID_FROM);
        }
        var siteUrl = request.siteUrl().isBlank() ? "" : MailSettings.siteUrl(request.siteUrl());
        if (siteUrl == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "siteUrl", MailSettings.INVALID_SITE_URL);
        }
        changes.saveIfChanged(MailSettings.HOST_KEY, settings.savedHost(), host, "STRING");
        changes.saveIfChanged(MailSettings.PORT_KEY, String.valueOf(settings.savedPort()), String.valueOf(request.port()), "NUMBER");
        changes.saveIfChanged(MailSettings.USERNAME_KEY, settings.savedUsername(), username, "STRING");
        changes.saveIfChanged(MailSettings.SECURITY_KEY, settings.savedSecurity().map(Enum::name).orElse(""), security, "STRING");
        changes.saveIfChanged(MailSettings.FROM_KEY, settings.savedFrom(), from, "STRING");
        changes.saveIfChanged(MailSettings.SITE_URL_KEY, settings.savedSiteUrl(), siteUrl, "STRING");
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
            throw new BusinessException(HttpStatus.BAD_REQUEST, "enabled", MAIL_NEEDED);
        }
        changes.saveIfChanged(EmailVerificationSettings.HOURS_KEY, String.valueOf(verification.hours()),
                String.valueOf(request.hours()), "NUMBER");
        changes.saveIfChanged(EmailVerificationSettings.DAILY_LIMIT_KEY, String.valueOf(verification.dailyLimit()),
                String.valueOf(request.dailyLimit()), "NUMBER");
        changes.saveIfChanged(EmailVerificationSettings.SUBJECT_KEY, verification.subject(), subject, "STRING");
        changes.saveIfChanged(EmailVerificationSettings.BODY_KEY, verification.body(), body, "STRING");
        changes.saveIfChanged(EmailVerificationSettings.ENABLED_KEY, String.valueOf(verification.enabled()),
                String.valueOf(request.enabled()), "BOOLEAN");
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
        changes.saveIfChanged(kind.subjectKey(), templates.subject(kind), subject, "STRING");
        changes.saveIfChanged(kind.bodyKey(), templates.body(kind), body, "STRING");
    }

    /** Sends a test mail and waits for the server; 400 with what went wrong (never the password). */
    @Transactional
    public void sendTest(String to) {
        var address = address(to);
        if (!mailService.available()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, MAIL_NEEDED);
        }
        var now = Instant.now();
        var last = lastTest.get();
        if (now.isBefore(last.plus(Duration.ofSeconds(TEST_GAP_SECONDS))) || !lastTest.compareAndSet(last, now)) {
            throw new BusinessException(HttpStatus.TOO_MANY_REQUESTS, TEST_WAIT);
        }
        auditRecorder.recordAdminAction(AuditAction.MAIL_TEST, null);
        try {
            mailService.sendNow(address, TEST_SUBJECT, TEST_TEXT);
        } catch (MailException | IllegalStateException e) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "메일을 보내지 못했습니다: " + reason(e));
        }
    }

    private static String address(String to) {
        try {
            var address = new InternetAddress(to == null ? "" : to.strip(), true);
            if (address.getAddress() == null || !address.getAddress().contains("@")) {
                throw new AddressException();
            }
            return address.getAddress();
        } catch (AddressException e) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "to", INVALID_TO);
        }
    }

    /** The innermost cause, on one line and short (SMTP servers answer in plain words; no password is ever in it). */
    static String reason(Throwable error) {
        var cause = error;
        while (cause.getCause() != null && cause.getCause() != cause) {
            cause = cause.getCause();
        }
        var message = cause.getMessage() == null ? cause.getClass().getSimpleName()
                : cause.getClass().getSimpleName() + " — " + cause.getMessage();
        message = message.replaceAll("\\s+", " ").strip();
        return message.length() > 300 ? message.substring(0, 300) + "…" : message;
    }
}
