package com.javaboard.service.member.verification;

import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.common.Placeholders;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The subjects and texts of the members' other mails (본인 확인 코드, 아이디 찾기, 비밀번호 재설정), which administrators
 * write on 메일 설정 like the verification mail's ({@link EmailVerificationSettings}): a subject of one line and a plain
 * text that must keep the mail's own placeholder (the code, the username or the link). Each mail may use only its own
 * placeholders and {@value EmailVerificationSettings#SITE_NAME}. The defaults are in the words the
 * user chose (사용자 결정 2027-01-01).
 */
@Component
public class MailTemplates implements SiteSettingDefinitions {

    public static final String CODE = "{확인코드}";
    public static final String MINUTES = "{유효분}";
    public static final String USERNAME = "{아이디}";
    public static final String LOGIN_LINK = "{로그인링크}";
    public static final String RESET_LINK = "{재설정링크}";
    public static final String HOURS = EmailVerificationSettings.HOURS;
    private static final String TITLE = "[" + EmailVerificationSettings.SITE_NAME + "] ";
    private static final String IGNORE = "\n\n요청하지 않았다면 이 메일을 무시하면 됩니다.";

    /** A mail whose subject and text administrators write; {@code id} names it in the admin API's path. */
    public enum Kind {
        REAUTH("reauth", "본인 확인 코드 메일", "mail.reauth_subject", TITLE + "본인 확인 코드 입니다", "mail.reauth_body",
                EmailVerificationSettings.GREETING + "본인 확인 코드는 " + CODE + " 입니다.\n코드는 " + MINUTES + "분 동안 한 번만 쓸 수 있습니다."
                        + "\n\n요청하지 않았다면 다른 사람이 로그인했을 수 있으니 비밀번호를 바꿔 주세요.", CODE, List.of(MINUTES)),
        FIND_USERNAME("find-username", "아이디 찾기 메일", "mail.find_username_subject", TITLE + "아이디 안내 입니다",
                "mail.find_username_body", EmailVerificationSettings.GREETING + "요청하신 아이디는 " + USERNAME + " 입니다.\n로그인: "
                        + LOGIN_LINK + IGNORE, USERNAME, List.of(LOGIN_LINK)),
        PASSWORD_RESET("password-reset", "비밀번호 재설정 메일", "mail.password_reset_subject", TITLE + "비밀번호 재설정 입니다",
                "mail.password_reset_body", EmailVerificationSettings.GREETING + "비밀번호 재설정은 아래 링크를 클릭하면 됩니다.\n링크는 "
                        + HOURS + "시간 동안 한 번만 쓸 수 있습니다.\n\n" + RESET_LINK + IGNORE + " 비밀번호는 바뀌지 않습니다.", RESET_LINK, List.of(HOURS));

        private final String id;
        private final String label;
        private final String subjectKey;
        private final String defaultSubject;
        private final String bodyKey;
        private final String defaultBody;
        private final String required;
        private final List<String> optional;

        Kind(String id, String label, String subjectKey, String defaultSubject, String bodyKey, String defaultBody,
             String required, List<String> optional) {
            this.id = id;
            this.label = label;
            this.subjectKey = subjectKey;
            this.defaultSubject = defaultSubject;
            this.bodyKey = bodyKey;
            this.defaultBody = defaultBody;
            this.required = required;
            this.optional = optional;
        }

        public String id() { return id; }
        public String label() { return label; }
        public String subjectKey() { return subjectKey; }
        public String bodyKey() { return bodyKey; }
        /** The placeholder the text must keep (without it the mail would be useless). */
        public String required() { return required; }

        /** Every placeholder the mail may use, the required one first after the site's name. */
        public List<String> placeholders() {
            var all = new ArrayList<String>(List.of(EmailVerificationSettings.SITE_NAME, required));
            all.addAll(optional);
            return List.copyOf(all);
        }

        /** The placeholders the text may use but need not keep. */
        private List<String> usable() {
            return placeholders().stream().filter(placeholder -> !placeholder.equals(required)).toList();
        }

        /** The text trimmed with Unix line ends, at most 5000 characters and with {@link #required()}. */
        public Optional<String> body(String value) {
            return EmailVerificationSettings.text(value, required);
        }

        public String invalidBody() {
            return EmailVerificationSettings.invalidText(required);
        }

        public static Optional<Kind> byId(String id) {
            return Arrays.stream(values()).filter(kind -> kind.id.equals(id)).findFirst();
        }
    }

    /** A filled-in mail. */
    public record Mail(String subject, String text) {
    }

    private final EmailVerificationSettings verification;
    private final Map<Kind, CachedSetting<String>> subjects = new EnumMap<>(Kind.class);
    private final Map<Kind, CachedSetting<String>> bodies = new EnumMap<>(Kind.class);

    public MailTemplates(SettingCache cache, EmailVerificationSettings verification) {
        this.verification = verification;
        for (var kind : Kind.values()) {
            subjects.put(kind, cache.of(kind.subjectKey, EmailVerificationSettings::subject,
                    kind.defaultSubject));
            bodies.put(kind, cache.of(kind.bodyKey, kind::body, kind.defaultBody));
        }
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
        return Arrays.stream(Kind.values()).flatMap(kind -> List.of(
                new SiteSettingDefinition(kind.subjectKey, "STRING", kind.defaultSubject, kind.label + " 제목 ("
                        + EmailVerificationSettings.SITE_NAME + " 사용 가능)", EmailVerificationSettings::subject,
                        EmailVerificationSettings.INVALID_SUBJECT),
                new SiteSettingDefinition(kind.bodyKey, "STRING", kind.defaultBody, kind.label + " 본문 (텍스트, "
                        + kind.required + " 필수, " + String.join("·", kind.usable()) + " 사용 가능)", kind::body, kind.invalidBody())).stream()).toList();
    }

    /** The subject as saved (placeholders as typed), for the admin screen. */
    public String subject(Kind kind) {
        return subjects.get(kind).get();
    }

    /** The text as saved (placeholders as typed), for the admin screen. */
    public String body(Kind kind) {
        return bodies.get(kind).get();
    }

    /**
     * The mail to send: the site's title and then {@code values} (placeholder to what replaces it) filled into the
     * saved subject and text. Values go in last so nothing in them is taken for a placeholder.
     */
    public Mail mail(Kind kind, Map<String, String> values) {
        return mail(subject(kind), body(kind), values);
    }

    /** A mail from a subject and text that need not be the saved ones. */
    Mail mail(String subject, String body, Map<String, String> values) {
        return new Mail(Placeholders.fill(verification.withSiteName(subject), values),
                Placeholders.fill(verification.withSiteName(body), values));
    }
}
