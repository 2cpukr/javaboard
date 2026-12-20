package com.javaboard.service.member.verification;

import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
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
 * placeholders and {@value EmailVerificationSettings#SITE_NAME}. The defaults are the words used before they could be
 * set.
 */
@Component
public class MailTemplates implements SiteSettingDefinitions {

    public static final String CODE = "{확인코드}";
    public static final String MINUTES = "{유효분}";
    public static final String USERNAME = "{아이디}";
    public static final String LOGIN_LINK = "{로그인링크}";
    public static final String RESET_LINK = "{재설정링크}";
    public static final String HOURS = EmailVerificationSettings.HOURS;
    private static final String IGNORE = "\n\n직접 요청하지 않았다면 이 메일을 무시하세요.";

    /** A mail whose subject and text administrators write; {@code id} names it in the admin API's path. */
    public enum Kind {
        REAUTH("reauth", "본인 확인 코드 메일", "mail.reauth_subject", "본인 확인 코드", "mail.reauth_body",
                "회원 정보를 바꾸거나 탈퇴하려면 아래 코드를 입력하세요. 코드는 " + MINUTES + "분 동안 한 번만 쓸 수 있습니다.\n\n"
                        + "확인 코드: " + CODE + "\n\n직접 요청하지 않았다면 누군가 내 계정에 로그인했을 수 있습니다. "
                        + "비밀번호를 정하거나 관리자에게 알리세요.", CODE, List.of(MINUTES)),
        FIND_USERNAME("find-username", "아이디 찾기 메일", "mail.find_username_subject", "아이디 안내",
                "mail.find_username_body", "요청하신 아이디입니다.\n\n아이디: " + USERNAME + "\n\n로그인: " + LOGIN_LINK + IGNORE,
                USERNAME, List.of(LOGIN_LINK)),
        PASSWORD_RESET("password-reset", "비밀번호 재설정 메일", "mail.password_reset_subject", "비밀번호 재설정",
                "mail.password_reset_body", "아래 링크에서 새 비밀번호를 정하세요. 링크는 " + HOURS + "시간 동안 한 번만 쓸 수 "
                        + "있습니다.\n\n" + RESET_LINK + IGNORE + " 비밀번호는 바뀌지 않습니다.", RESET_LINK, List.of(HOURS));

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

    public MailTemplates(SiteSettingRepository repository, EmailVerificationSettings verification,
                         @Value("${javaboard.mail.cache-ttl:30s}") Duration ttl) {
        this.verification = verification;
        for (var kind : Kind.values()) {
            subjects.put(kind, new CachedSetting<>(repository, kind.subjectKey, EmailVerificationSettings::subject,
                    kind.defaultSubject, ttl));
            bodies.put(kind, new CachedSetting<>(repository, kind.bodyKey, kind::body, kind.defaultBody, ttl));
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
                        + kind.required + " 필수)", kind::body, kind.invalidBody())).stream()).toList();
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
        return new Mail(fill(verification.withSiteName(subject(kind)), values),
                fill(verification.withSiteName(body(kind)), values));
    }

    private static String fill(String template, Map<String, String> values) {
        var text = new StringBuilder();
        int at = 0;
        while (at < template.length()) {
            int found = -1;
            String placeholder = null;
            for (var candidate : values.keySet()) {
                int index = template.indexOf(candidate, at);
                if (index >= 0 && (found < 0 || index < found)) {
                    found = index;
                    placeholder = candidate;
                }
            }
            if (placeholder == null) {
                break;
            }
            text.append(template, at, found).append(values.get(placeholder));
            at = found + placeholder.length();
        }
        return text.append(template, at, template.length()).toString();
    }

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        for (var kind : Kind.values()) {
            if (kind.subjectKey.equals(event.key())) {
                subjects.get(kind).evict();
            }
            if (kind.bodyKey.equals(event.key())) {
                bodies.get(kind).evict();
            }
        }
    }
}
