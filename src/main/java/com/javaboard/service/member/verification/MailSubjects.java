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
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The subjects of the members' other mails (본인 확인 코드, 아이디 안내, 비밀번호 재설정), which administrators set on
 * 메일 설정 like the verification mail's ({@link EmailVerificationSettings}): one line each, {@value
 * EmailVerificationSettings#SITE_NAME} for the site's title. The defaults are the subjects used before they could be set.
 */
@Component
public class MailSubjects implements SiteSettingDefinitions {

    /** A mail whose subject administrators set. */
    public enum Kind {
        REAUTH("mail.reauth_subject", "본인 확인 코드", "본인 확인 코드 메일 제목"),
        FIND_USERNAME("mail.find_username_subject", "아이디 안내", "아이디 찾기 메일 제목"),
        PASSWORD_RESET("mail.password_reset_subject", "비밀번호 재설정", "비밀번호 재설정 메일 제목");

        private final String key;
        private final String defaultSubject;
        private final String label;

        Kind(String key, String defaultSubject, String label) {
            this.key = key;
            this.defaultSubject = defaultSubject;
            this.label = label;
        }

        public String key() { return key; }
        public String label() { return label; }
    }

    private final EmailVerificationSettings verification;
    private final Map<Kind, CachedSetting<String>> subjects = new EnumMap<>(Kind.class);

    public MailSubjects(SiteSettingRepository repository, EmailVerificationSettings verification,
                        @Value("${javaboard.mail.cache-ttl:30s}") Duration ttl) {
        this.verification = verification;
        for (var kind : Kind.values()) {
            subjects.put(kind, new CachedSetting<>(repository, kind.key, EmailVerificationSettings::subject,
                    kind.defaultSubject, ttl));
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
        return Arrays.stream(Kind.values()).map(kind -> new SiteSettingDefinition(kind.key, "STRING", kind.defaultSubject,
                kind.label + " (" + EmailVerificationSettings.SITE_NAME + " 사용 가능)", EmailVerificationSettings::subject,
                EmailVerificationSettings.INVALID_SUBJECT)).toList();
    }

    /** The subject as saved (with {@value EmailVerificationSettings#SITE_NAME} as typed), for the admin screen. */
    public String saved(Kind kind) {
        return subjects.get(kind).get();
    }

    /** The subject to send, with the site's title filled in. */
    public String subject(Kind kind) {
        return verification.withSiteName(saved(kind));
    }

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        subjects.forEach((kind, cached) -> {
            if (kind.key.equals(event.key())) {
                cached.evict();
            }
        });
    }
}
