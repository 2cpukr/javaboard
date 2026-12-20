package com.javaboard.service.member.verification;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Email verification at sign-up, edited on the admin screen 메일 설정: whether it is on, how long a link works, how
 * many verification and recovery mails the site sends a day, and the mail's subject and text (plain text, the site's
 * own words). The template may use only {@value #SITE_NAME}, {@value #LINK} (required) and {@value #HOURS}: nothing a
 * visitor typed (nickname, username) goes into the mail, so a spammer cannot use sign-up to mail their own words.
 */
@Component
public class EmailVerificationSettings implements SiteSettingDefinitions {

    public static final String ENABLED_KEY = "member.email_verification";
    public static final String HOURS_KEY = "member.email_verification_hours";
    public static final String DAILY_LIMIT_KEY = "mail.daily_limit";
    public static final String SUBJECT_KEY = "mail.verification_subject";
    public static final String BODY_KEY = "mail.verification_body";
    static final String SITE_TITLE_KEY = "site.title";
    public static final String SITE_NAME = "{사이트이름}";
    public static final String LINK = "{인증링크}";
    public static final String HOURS = "{유효시간}";
    public static final int MIN_HOURS = 1;
    public static final int MAX_HOURS = 168;
    public static final int DEFAULT_HOURS = 24;
    public static final int MAX_DAILY_LIMIT = 100_000;
    public static final int DEFAULT_DAILY_LIMIT = 500;
    public static final int MAX_SUBJECT_LENGTH = 150;
    public static final int MAX_BODY_LENGTH = 5000;
    static final String DEFAULT_SUBJECT = "[" + SITE_NAME + "] 이메일 인증";
    static final String DEFAULT_BODY = SITE_NAME + " 회원가입 이메일 인증입니다.\n\n아래 링크를 열어 인증을 마치세요. 링크는 " + HOURS
            + "시간 동안 한 번만 쓸 수 있습니다.\n\n" + LINK + "\n\n가입하지 않았다면 이 메일을 무시하세요.";
    public static final String INVALID_HOURS = "인증 링크 유효 시간은 " + MIN_HOURS + "~" + MAX_HOURS + "시간이어야 합니다.";
    public static final String INVALID_DAILY_LIMIT = "하루 발송 한도는 0~" + MAX_DAILY_LIMIT + "통이어야 합니다(0이면 제한 없음).";
    public static final String INVALID_SUBJECT = "제목은 " + MAX_SUBJECT_LENGTH + "자 이내 한 줄로 입력하세요.";
    public static final String INVALID_BODY = invalidText(LINK);

    private final CachedSetting<Boolean> enabled;
    private final CachedSetting<Integer> hours;
    private final CachedSetting<Integer> dailyLimit;
    private final CachedSetting<String> subject;
    private final CachedSetting<String> body;
    private final CachedSetting<String> siteTitle;
    private final Map<String, CachedSetting<?>> byKey;

    public EmailVerificationSettings(SiteSettingRepository repository,
                                     @Value("${javaboard.mail.cache-ttl:30s}") Duration ttl) {
        this.enabled = new CachedSetting<>(repository, ENABLED_KEY, value -> Optional.of(Boolean.parseBoolean(value)), false, ttl);
        this.hours = new CachedSetting<>(repository, HOURS_KEY,
                value -> Optional.of(SiteSettingDefinition.clampedNumber(value, MIN_HOURS, MAX_HOURS, DEFAULT_HOURS)),
                DEFAULT_HOURS, ttl);
        this.dailyLimit = new CachedSetting<>(repository, DAILY_LIMIT_KEY,
                value -> Optional.of(SiteSettingDefinition.clampedNumber(value, 0, MAX_DAILY_LIMIT, DEFAULT_DAILY_LIMIT)),
                DEFAULT_DAILY_LIMIT, ttl);
        this.subject = new CachedSetting<>(repository, SUBJECT_KEY, EmailVerificationSettings::subject, DEFAULT_SUBJECT, ttl);
        this.body = new CachedSetting<>(repository, BODY_KEY, EmailVerificationSettings::body, DEFAULT_BODY, ttl);
        this.siteTitle = new CachedSetting<>(repository, SITE_TITLE_KEY,
                value -> Optional.ofNullable(value).map(String::strip).filter(title -> !title.isEmpty()), "Javaboard", ttl);
        this.byKey = Map.of(ENABLED_KEY, enabled, HOURS_KEY, hours, DAILY_LIMIT_KEY, dailyLimit, SUBJECT_KEY, subject,
                BODY_KEY, body, SITE_TITLE_KEY, siteTitle);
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
                SiteSettingDefinition.bool(ENABLED_KEY, false,
                        "가입 이메일 인증: 가입하면 레벨 1, 인증하면 레벨 2. 켜야 아이디·비밀번호 찾기를 씀(인증한 이메일로만) (관리자 > 메일 설정 화면에서 수정)"),
                SiteSettingDefinition.number(HOURS_KEY, DEFAULT_HOURS, MIN_HOURS, MAX_HOURS, "인증 링크 유효 시간(시간)", INVALID_HOURS),
                SiteSettingDefinition.number(DAILY_LIMIT_KEY, DEFAULT_DAILY_LIMIT, 0, MAX_DAILY_LIMIT,
                        "사이트 전체 하루 인증·찾기 메일 발송 한도 (0이면 제한 없음)", INVALID_DAILY_LIMIT),
                new SiteSettingDefinition(SUBJECT_KEY, "STRING", DEFAULT_SUBJECT, "인증 메일 제목",
                        EmailVerificationSettings::subject, INVALID_SUBJECT),
                new SiteSettingDefinition(BODY_KEY, "STRING", DEFAULT_BODY, "인증 메일 본문 (텍스트, " + LINK + " 필수)",
                        EmailVerificationSettings::body, INVALID_BODY));
    }

    public boolean enabled() { return enabled.get(); }
    public int hours() { return hours.get(); }
    public int dailyLimit() { return dailyLimit.get(); }
    public String subject() { return subject.get(); }
    public String body() { return body.get(); }

    /** The mail for a link: subject and text with the placeholders filled in. */
    public Mail mail(String link) {
        return new Mail(fill(subject(), link), fill(body(), link));
    }

    public record Mail(String subject, String text) {
    }

    private String fill(String template, String link) {
        return withSiteName(template).replace(HOURS, String.valueOf(hours())).replace(LINK, link);
    }

    /** The text with {@value #SITE_NAME} replaced by the site's title. */
    public String withSiteName(String template) {
        return template.replace(SITE_NAME, siteTitle.get());
    }

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        var setting = byKey.get(event.key());
        if (setting != null) {
            setting.evict();
        }
    }

    /** One line, trimmed, at most {@value #MAX_SUBJECT_LENGTH} characters. */
    public static Optional<String> subject(String value) {
        var line = value == null ? "" : value.strip();
        return !line.isEmpty() && line.length() <= MAX_SUBJECT_LENGTH && line.chars().noneMatch(Character::isISOControl)
                ? Optional.of(line) : Optional.empty();
    }

    /** Trimmed text with Unix line ends, at most {@value #MAX_BODY_LENGTH} characters, containing {@value #LINK}. */
    public static Optional<String> body(String value) {
        return text(value, LINK);
    }

    /** A mail text trimmed with Unix line ends, at most {@value #MAX_BODY_LENGTH} characters, containing {@code required}. */
    public static Optional<String> text(String value, String required) {
        var text = value == null ? "" : value.replace("\r\n", "\n").replace('\r', '\n').strip();
        return text.length() <= MAX_BODY_LENGTH && text.contains(required) ? Optional.of(text) : Optional.empty();
    }

    /** The message for a text {@link #text} refuses. */
    public static String invalidText(String required) {
        return "본문은 " + MAX_BODY_LENGTH + "자 이내로, " + required + "를 넣어 입력하세요.";
    }
}
