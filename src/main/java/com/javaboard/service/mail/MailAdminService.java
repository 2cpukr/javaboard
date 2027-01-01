package com.javaboard.service.mail;

import com.javaboard.domain.audit.AuditAction;
import com.javaboard.dto.mail.MailServerRequest;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.audit.AuditRecorder;
import com.javaboard.service.settings.SettingChanges;
import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;
import org.springframework.http.HttpStatus;
import org.springframework.mail.MailException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicReference;

/**
 * The 메일 설정 screen (menu {@value #MENU}, super administrators only, since the server address decides where the
 * site connects): the services the mails go through ({@link MailRoutes}), the other SMTP server (keys
 * and the password stay in the environment) and a test mail that waits for the server
 * and says what went wrong. The screen's view, email verification and the members' mails are
 * {@code service.member.verification.MemberMailAdminService}. Settings are saved through
 * {@link SettingChanges} (audited by key, never the value); a test mail is audited as {@code MAIL_TEST} without the
 * address and may be sent once every {@value #TEST_GAP_SECONDS} seconds.
 */
@Service
public class MailAdminService {

    public static final String MENU = "mail";
    static final int TEST_GAP_SECONDS = 10;
    public static final String MAIL_NEEDED = "메일을 보낼 서비스와 보내는 주소, 사이트 주소를 먼저 설정하세요.";
    public static final String INVALID_TO = "받을 이메일 주소를 다시 입력하세요.";
    public static final String SAME_TWICE = "대신 쓸 서비스는 먼저 쓸 서비스와 다른 것으로 고르세요.";
    public static final String NOT_READY = "에 필요한 키나 주소가 아직 없습니다. 저장하고 서버 .env를 확인하세요.";
    public static final String TEST_WAIT = "테스트 메일은 " + TEST_GAP_SECONDS + "초에 한 번 보낼 수 있습니다.";
    static final String TEST_SUBJECT = "테스트 메일";
    static final String TEST_TEXT = "메일 설정에서 보낸 테스트 메일입니다. 이 메일이 보이면 메일 발송이 동작합니다.";

    private final MailRoutes routes;
    private final MailSettings settings;
    private final SettingChanges changes;
    private final MailService mailService;
    private final AuditRecorder auditRecorder;
    private final AtomicReference<Instant> lastTest = new AtomicReference<>(Instant.EPOCH);

    public MailAdminService(MailRoutes routes, MailSettings settings, SettingChanges changes, MailService mailService,
                            AuditRecorder auditRecorder) {
        this.routes = routes;
        this.settings = settings;
        this.changes = changes;
        this.mailService = mailService;
        this.auditRecorder = auditRecorder;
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
        updateServices(request);
        changes.saveIfChanged(MailSettings.HOST_KEY, settings.savedHost(), host);
        changes.saveIfChanged(MailSettings.PORT_KEY, String.valueOf(settings.savedPort()), String.valueOf(request.port()));
        changes.saveIfChanged(MailSettings.USERNAME_KEY, settings.savedUsername(), username);
        changes.saveIfChanged(MailSettings.SECURITY_KEY, settings.savedSecurity().map(Enum::name).orElse(""), security);
        changes.saveIfChanged(MailSettings.FROM_KEY, settings.savedFrom(), from);
        changes.saveIfChanged(MailSettings.SITE_URL_KEY, settings.savedSiteUrl(), siteUrl);
    }

    private void updateServices(MailServerRequest request) {
        var first = request.first() == null ? routes.first().id() : request.first();
        var saved = routes.second().map(MailProvider::id).orElse(MailRoutes.NONE);
        var second = request.second() == null ? saved : request.second();
        if (request.second() != null && second.equals(first)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "second", SAME_TWICE);
        }
        changes.saveIfChanged(MailRoutes.FIRST_KEY, routes.first().id(), first);
        changes.saveIfChanged(MailRoutes.SECOND_KEY, saved, second);
        updateDaily(MailProvider.RESEND, request.resendDaily());
        updateDaily(MailProvider.BREVO, request.brevoDaily());
    }

    private void updateDaily(MailProvider provider, Integer limit) {
        if (limit != null) {
            changes.saveIfChanged(MailRoutes.dailyKey(provider), String.valueOf(routes.dailyLimit(provider)), String.valueOf(limit));
        }
    }

    /**
     * Sends a test mail and waits for the server; 400 with what went wrong (never the password). Through the chosen
     * {@code service} alone, or when null as the site's mails go.
     */
    @Transactional
    public void sendTest(String to, String service) {
        var provider = service == null ? null : MailProvider.of(service).filter(routes.chosen()::contains)
                .orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, "service", "저장한 서비스 가운데 고르세요."));
        sendTest(provider, to, TEST_SUBJECT, TEST_TEXT);
    }

    /** {@link #sendTest(String, String)} with a mail of the caller's: how one of the site's own mails arrives. */
    @Transactional
    public void sendTest(String to, String subject, String text) {
        sendTest(null, to, subject, text);
    }

    private void sendTest(MailProvider provider, String to, String subject, String text) {
        var address = address(to);
        if (!mailService.available()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, MAIL_NEEDED);
        }
        if (provider != null && !routes.ready(provider)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, provider.label() + NOT_READY);
        }
        var now = Instant.now();
        var last = lastTest.get();
        if (now.isBefore(last.plus(Duration.ofSeconds(TEST_GAP_SECONDS))) || !lastTest.compareAndSet(last, now)) {
            throw new BusinessException(HttpStatus.TOO_MANY_REQUESTS, TEST_WAIT);
        }
        auditRecorder.recordAdminAction(AuditAction.MAIL_TEST, null);
        try {
            mailService.sendNow(provider, address, subject, text);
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
