package com.javaboard.service.mail;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import com.javaboard.repository.settings.SiteSettingRepository;
import jakarta.mail.internet.AddressException;
import jakarta.mail.internet.InternetAddress;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * The SMTP server the site's mails go through, edited on the admin screen 메일 설정 (site settings {@code mail.*}): host,
 * port, account, connection security, sender address and the site's public address for links. A value left empty
 * there falls back to the environment ({@code JAVABOARD_MAIL_*}, {@code JAVABOARD_SITE_URL}); the SMTP password is
 * only ever read from the environment ({@code JAVABOARD_MAIL_PASSWORD}). Mail is on when a host, a valid sender
 * address and a valid site address are known.
 */
@Component
public class MailSettings implements SiteSettingDefinitions {

    public static final String HOST_KEY = "mail.host";
    public static final String PORT_KEY = "mail.port";
    public static final String USERNAME_KEY = "mail.username";
    public static final String SECURITY_KEY = "mail.security";
    public static final String FROM_KEY = "mail.from";
    public static final String SITE_URL_KEY = "mail.site_url";
    public static final int MAX_HOST_LENGTH = 253;
    public static final int MAX_USERNAME_LENGTH = 200;
    public static final String INVALID_HOST = "메일 서버 주소를 다시 입력하세요.";
    public static final String INVALID_PORT = "포트는 1~65535여야 합니다(0이면 서버 환경설정).";
    public static final String INVALID_USERNAME = "아이디는 " + MAX_USERNAME_LENGTH + "자 이내로, 공백 없이 입력하세요.";
    public static final String INVALID_FROM = "보내는 주소는 이메일 주소여야 합니다(예: Javaboard <no-reply@example.com>).";
    public static final String INVALID_SITE_URL = "사이트 주소는 http:// 또는 https://로 시작하고 경로가 없어야 합니다.";

    /** What the environment gives for values left empty on the screen. */
    public record Environment(String host, int port, String username, MailSecurity security, String from,
                              String siteUrl, boolean hasPassword) {
    }

    private final Environment environment;
    private final String password;
    private final CachedSetting<String> host;
    private final CachedSetting<Integer> port;
    private final CachedSetting<String> username;
    private final CachedSetting<Optional<MailSecurity>> security;
    private final CachedSetting<String> from;
    private final CachedSetting<String> siteUrl;
    private final Map<String, CachedSetting<?>> byKey;

    public MailSettings(SiteSettingRepository repository,
                        @Value("${javaboard.mail.host:}") String envHost,
                        @Value("${javaboard.mail.port:587}") int envPort,
                        @Value("${javaboard.mail.username:}") String envUsername,
                        @Value("${javaboard.mail.password:}") String password,
                        @Value("${javaboard.mail.starttls:true}") boolean envStarttls,
                        @Value("${javaboard.mail.ssl:false}") boolean envSsl,
                        @Value("${javaboard.mail.from:}") String envFrom,
                        @Value("${javaboard.site-url:}") String envSiteUrl,
                        @Value("${javaboard.mail.cache-ttl:30s}") Duration ttl) {
        this.password = password == null ? "" : password;
        this.environment = new Environment(host(envHost).orElse(""), envPort,
                username(envUsername).orElse(""), envSsl ? MailSecurity.SSL : envStarttls ? MailSecurity.STARTTLS : MailSecurity.NONE,
                Optional.ofNullable(sender(envFrom)).orElse(""), Optional.ofNullable(siteUrl(envSiteUrl)).orElse(""),
                !this.password.isEmpty());
        this.host = new CachedSetting<>(repository, HOST_KEY, MailSettings::host, "", ttl);
        this.port = new CachedSetting<>(repository, PORT_KEY,
                value -> SiteSettingDefinition.wholeNumber(value, 0, 65535).map(Integer::valueOf), 0, ttl);
        this.username = new CachedSetting<>(repository, USERNAME_KEY, MailSettings::username, "", ttl);
        this.security = new CachedSetting<>(repository, SECURITY_KEY, value -> Optional.of(security(value)),
                Optional.empty(), ttl);
        this.from = new CachedSetting<>(repository, FROM_KEY, value -> Optional.ofNullable(optionalSender(value)), "", ttl);
        this.siteUrl = new CachedSetting<>(repository, SITE_URL_KEY, value -> Optional.ofNullable(optionalSiteUrl(value)), "", ttl);
        this.byKey = Map.of(HOST_KEY, host, PORT_KEY, port, USERNAME_KEY, username, SECURITY_KEY, security,
                FROM_KEY, from, SITE_URL_KEY, siteUrl);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.MAIL;
    }

    @Override
    public String settingsPage() {
        return "/admin/mail";
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(
                new SiteSettingDefinition(HOST_KEY, "STRING", "", "메일(SMTP) 서버 주소 (관리자 > 메일 설정 화면에서 수정, 비우면 서버 환경설정)",
                        MailSettings::host, INVALID_HOST),
                SiteSettingDefinition.number(PORT_KEY, 0, 0, 65535, "메일 서버 포트 (0이면 서버 환경설정)", INVALID_PORT),
                new SiteSettingDefinition(USERNAME_KEY, "STRING", "", "메일 서버 아이디 (비밀번호는 서버 환경설정 JAVABOARD_MAIL_PASSWORD)",
                        MailSettings::username, INVALID_USERNAME),
                new SiteSettingDefinition(SECURITY_KEY, "STRING", "", "메일 서버 연결 보안: STARTTLS, SSL, NONE (비우면 서버 환경설정)",
                        value -> Optional.of(security(value).map(Enum::name).orElse("")), null),
                new SiteSettingDefinition(FROM_KEY, "STRING", "", "보내는 주소 (비우면 서버 환경설정)",
                        value -> Optional.ofNullable(optionalSender(value)), INVALID_FROM),
                new SiteSettingDefinition(SITE_URL_KEY, "STRING", "", "메일 안 링크의 사이트 주소 (비우면 서버 환경설정)",
                        value -> Optional.ofNullable(optionalSiteUrl(value)), INVALID_SITE_URL));
    }

    /** The server in use, when complete. Call inside a read-only transaction. */
    public Optional<MailServer> server() {
        var hostName = or(host.get(), environment.host());
        var sender = or(from.get(), environment.from());
        var site = or(siteUrl.get(), environment.siteUrl());
        if (hostName.isEmpty() || sender.isEmpty() || site.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new MailServer(hostName, port.get() > 0 ? port.get() : environment.port(),
                or(username.get(), environment.username()), security.get().orElse(environment.security()), sender, site));
    }

    /** The site's address in use ({@code https://example.com}, no path), "" when neither the screen nor the environment sets it. */
    public String siteUrl() {
        return or(siteUrl.get(), environment.siteUrl());
    }

    public boolean configured() {
        return server().isPresent();
    }

    /** The SMTP password (environment only); never shown or logged. */
    String password() {
        return password;
    }

    public Environment environment() {
        return environment;
    }

    /** The values saved on the screen ("" or 0 where the environment is used). */
    public String savedHost() { return host.get(); }
    public int savedPort() { return port.get(); }
    public String savedUsername() { return username.get(); }
    public Optional<MailSecurity> savedSecurity() { return security.get(); }
    public String savedFrom() { return from.get(); }
    public String savedSiteUrl() { return siteUrl.get(); }

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        var setting = byKey.get(event.key());
        if (setting != null) {
            setting.evict();
        }
    }

    private static String or(String value, String fallback) {
        return value.isEmpty() ? fallback : value;
    }

    /** A host name or IP address as stored (trimmed, lower case); empty for "" and refused when not a host. */
    public static Optional<String> host(String value) {
        var host = value == null ? "" : value.strip().toLowerCase(Locale.ROOT);
        return host.length() <= MAX_HOST_LENGTH && host.matches("[a-z0-9.:\\[\\]-]*") ? Optional.of(host) : Optional.empty();
    }

    public static Optional<String> username(String value) {
        var name = value == null ? "" : value.strip();
        return name.length() <= MAX_USERNAME_LENGTH && name.chars().allMatch(c -> c > ' ' && c != 127)
                ? Optional.of(name) : Optional.empty();
    }

    /** STARTTLS, SSL or NONE in any case; empty for "" or anything else. */
    public static Optional<MailSecurity> security(String value) {
        var name = value == null ? "" : value.strip().toUpperCase(Locale.ROOT);
        for (var candidate : MailSecurity.values()) {
            if (candidate.name().equals(name)) {
                return Optional.of(candidate);
            }
        }
        return Optional.empty();
    }

    /** "" stays ""; otherwise the address in its standard form, or null when it is not one. */
    private static String optionalSender(String value) {
        return value == null || value.isBlank() ? "" : sender(value);
    }

    private static String optionalSiteUrl(String value) {
        return value == null || value.isBlank() ? "" : siteUrl(value);
    }

    /** A sender address ({@code Name <a@b.c>} or {@code a@b.c}) in standard form; null when it is not one. */
    public static String sender(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            var address = new InternetAddress(value.strip(), true);
            return address.toString();
        } catch (AddressException e) {
            return null;
        }
    }

    /** {@code scheme://host[:port]} without a trailing slash; null when it is not an http(s) address without a path. */
    public static String siteUrl(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            var uri = URI.create(value.strip().replaceAll("/+$", ""));
            var scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            if (!(scheme.equals("http") || scheme.equals("https")) || uri.getHost() == null || uri.getRawUserInfo() != null
                    || !(uri.getRawPath() == null || uri.getRawPath().isEmpty()) || uri.getRawQuery() != null
                    || uri.getRawFragment() != null) {
                return null;
            }
            return scheme + "://" + uri.getRawAuthority();
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
