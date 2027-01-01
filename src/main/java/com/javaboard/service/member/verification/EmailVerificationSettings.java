package com.javaboard.service.member.verification;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.NumberSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/**
 * Email verification at sign-up, edited on the admin screen 메일 설정: whether it is on, how long a link works,
 * and the mail's subject and text (plain text, the site's own words). The template may use only {@value #SITE_NAME}, {@value #LINK} (required) and {@value #HOURS}: nothing a
 * visitor typed (nickname, username) goes into the mail, so a spammer cannot use sign-up to mail their own words.
 */
@Component
public class EmailVerificationSettings implements SiteSettingDefinitions {

    public static final String ENABLED_KEY = "member.email_verification";
    public static final String HOURS_KEY = "member.email_verification_hours";
    public static final String SUBJECT_KEY = "mail.verification_subject";
    public static final String BODY_KEY = "mail.verification_body";
    static final String SITE_TITLE_KEY = "site.title";
    public static final String SITE_NAME = "{사이트이름}";
    public static final String LINK = "{인증링크}";
    public static final String HOURS = "{유효시간}";
    public static final int MIN_HOURS = 1;
    public static final int MAX_HOURS = 168;
    public static final int MAX_SUBJECT_LENGTH = 150;
    public static final int MAX_BODY_LENGTH = 5000;
    /** What every member mail begins with (사용자 결정 2027-01-01). */
    static final String GREETING = "안녕하세요.\n\n" + SITE_NAME + " 입니다.\n\n";
    static final String DEFAULT_SUBJECT = "[" + SITE_NAME + "] 회원가입 이메일 인증 입니다";
    static final String DEFAULT_BODY = GREETING + "회원가입 이메일 인증은 아래 링크를 클릭하면 됩니다.\n링크는 " + HOURS
            + "시간 동안 한 번만 쓸 수 있습니다.\n\n" + LINK + "\n\n가입하지 않았다면 이 메일을 무시하면 됩니다.";
    /** Every placeholder the mail may use. */
    public static final List<String> PLACEHOLDERS = List.of(SITE_NAME, LINK, HOURS);
    public static final String INVALID_HOURS = "인증 링크 유효 시간은 " + MIN_HOURS + "~" + MAX_HOURS + "시간이어야 합니다.";
    public static final String INVALID_SUBJECT = "제목은 " + MAX_SUBJECT_LENGTH + "자 이내 한 줄로 입력하세요.";
    public static final String INVALID_BODY = invalidText(LINK);
    private static final NumberSetting HOURS_SETTING = new NumberSetting(HOURS_KEY, 24,
            MIN_HOURS, MAX_HOURS);
    private static final SiteSettingDefinition ENABLED = SiteSettingDefinition.bool(ENABLED_KEY, false,
            "가입 이메일 인증: 가입하면 레벨 1, 인증하면 레벨 2. 켜야 아이디·비밀번호 찾기를 씀(인증한 이메일로만) (관리자 > 메일 설정 화면에서 수정)");

    private final CachedSetting<Boolean> enabled;
    private final CachedSetting<Integer> hours;
    private final CachedSetting<String> subject;
    private final CachedSetting<String> body;
    private final CachedSetting<String> siteTitle;

    public EmailVerificationSettings(SettingCache cache) {
        this.enabled = cache.flag(ENABLED);
        this.hours = cache.number(HOURS_SETTING);
        this.subject = cache.of(SUBJECT_KEY, EmailVerificationSettings::subject, DEFAULT_SUBJECT);
        this.body = cache.of(BODY_KEY, EmailVerificationSettings::body, DEFAULT_BODY);
        this.siteTitle = cache.of(SITE_TITLE_KEY,
                value -> Optional.ofNullable(value).map(String::strip).filter(title -> !title.isEmpty()), "Javaboard");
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
                ENABLED,
                HOURS_SETTING.definition("가입 이메일 인증 링크 유효 시간(시간, " + MIN_HOURS + "~" + MAX_HOURS + ")", INVALID_HOURS),
                new SiteSettingDefinition(SUBJECT_KEY, "STRING", DEFAULT_SUBJECT, "가입 이메일 인증 메일 제목 (" + SITE_NAME + " 사용 가능)",
                        EmailVerificationSettings::subject, INVALID_SUBJECT),
                new SiteSettingDefinition(BODY_KEY, "STRING", DEFAULT_BODY, "가입 이메일 인증 메일 본문 (텍스트, " + LINK + " 필수, " + SITE_NAME + "·" + HOURS + " 사용 가능)",
                        EmailVerificationSettings::body, INVALID_BODY));
    }

    public boolean enabled() { return enabled.get(); }
    public int hours() { return hours.get(); }
    public String subject() { return subject.get(); }
    public String body() { return body.get(); }

    /** The mail for a link: subject and text with the placeholders filled in. */
    public MailTemplates.Mail mail(String link) {
        return mail(subject(), body(), hours(), link);
    }

    /** {@link #mail(String)} with a subject, text and hours that need not be the saved ones. */
    MailTemplates.Mail mail(String subject, String body, int hours, String link) {
        return new MailTemplates.Mail(fill(subject, hours, link), fill(body, hours, link));
    }

    private String fill(String template, int hours, String link) {
        return withSiteName(template).replace(HOURS, String.valueOf(hours)).replace(LINK, link);
    }

    /** The text with {@value #SITE_NAME} replaced by the site's title. */
    public String withSiteName(String template) {
        return template.replace(SITE_NAME, siteTitle.get());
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
