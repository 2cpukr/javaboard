package com.javaboard.service.marketing;

import com.javaboard.service.common.Placeholders;
import com.javaboard.service.member.verification.EmailVerificationSettings;
import com.javaboard.service.settings.GeneralSiteSettings;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import com.javaboard.service.settings.StoredSettings;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The words of the two-yearly reminder of the marketing consent ({@link MarketingConsentReminders}), which
 * administrators write on the mailing screen ({@link MarketingConsentNoticeAdmin}): a title of one line
 * and a plain text. The text must keep {@value #AGREED_ON} and {@value #WHERE_TO_STOP}, which the law asks the reminder
 * to tell; {@value #SITE_NAME} and {@value #CHANNELS} are optional.
 */
@Component
public class MarketingConsentNotice implements SiteSettingDefinitions {

    public static final String SUBJECT_KEY = "marketing.consent_notice_subject";
    public static final String BODY_KEY = "marketing.consent_notice_body";
    public static final String SITE_NAME = EmailVerificationSettings.SITE_NAME;
    public static final String AGREED_ON = "{동의날짜}";
    public static final String CHANNELS = "{받는방법}";
    public static final String WHERE_TO_STOP = "{그만받는곳}";
    /** What {@value #WHERE_TO_STOP} becomes: where members change the consent. */
    public static final String STOP_PLACE = "마이페이지 > 내 정보의 \"선택 동의\"";
    public static final List<String> PLACEHOLDERS = List.of(SITE_NAME, AGREED_ON, CHANNELS, WHERE_TO_STOP);
    public static final String DEFAULT_SUBJECT = "[" + SITE_NAME + "] 마케팅 정보 수신 동의 안내";
    public static final String DEFAULT_BODY = "회원님은 " + AGREED_ON + "에 " + SITE_NAME + "의 마케팅 정보 수신에 동의하셨습니다(받는 방법: "
            + CHANNELS + ").\n법에 따라 2년마다 동의 사실을 알려 드립니다.\n\n계속 받으시려면 아무것도 하지 않으셔도 됩니다. "
            + "그만 받으시려면 " + WHERE_TO_STOP + "에서 바꿀 수 있습니다.";
    public static final String INVALID_BODY = "본문은 " + EmailVerificationSettings.MAX_BODY_LENGTH + "자 이내로, " + AGREED_ON
            + "와 " + WHERE_TO_STOP + "를 넣어 입력하세요.";

    /** A filled-in reminder. */
    public record Text(String subject, String body) {
    }

    private final StoredSettings settings;
    private final GeneralSiteSettings site;

    public MarketingConsentNotice(StoredSettings settings, GeneralSiteSettings site) {
        this.settings = settings;
        this.site = site;
    }

    @Override
    public String settingGroup() {
        return SettingGroups.POLICY;
    }

    @Override
    public String settingsPage() {
        return "/admin/marketing";
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(
                new SiteSettingDefinition(SUBJECT_KEY, "STRING", DEFAULT_SUBJECT, "마케팅 동의 2년 안내 제목 (" + SITE_NAME
                        + " 사용 가능)", EmailVerificationSettings::subject, EmailVerificationSettings.INVALID_SUBJECT),
                new SiteSettingDefinition(BODY_KEY, "STRING", DEFAULT_BODY, "마케팅 동의 2년 안내 본문 (텍스트, " + AGREED_ON
                        + "·" + WHERE_TO_STOP + " 필수)", MarketingConsentNotice::body, INVALID_BODY));
    }

    /** The text trimmed with Unix line ends, at most the mail text's length and with both required placeholders. */
    public static Optional<String> body(String value) {
        return EmailVerificationSettings.text(value, AGREED_ON).filter(text -> text.contains(WHERE_TO_STOP));
    }

    /** The title as saved (placeholders as typed). */
    @Transactional(readOnly = true)
    public String subject() {
        return saved(SUBJECT_KEY).flatMap(EmailVerificationSettings::subject).orElse(DEFAULT_SUBJECT);
    }

    /** The text as saved (placeholders as typed). */
    @Transactional(readOnly = true)
    public String body() {
        return saved(BODY_KEY).flatMap(MarketingConsentNotice::body).orElse(DEFAULT_BODY);
    }

    /** The reminder for a member who agreed on {@code agreedOn} and receives marketing by {@code channels}. */
    @Transactional(readOnly = true)
    public Text fill(String agreedOn, String channels) {
        return fill(new Text(subject(), body()), agreedOn, channels);
    }

    /** The same with these words instead of the saved ones. */
    Text fill(Text words, String agreedOn, String channels) {
        var values = Map.of(SITE_NAME, site.title(), AGREED_ON, agreedOn, CHANNELS, channels, WHERE_TO_STOP, STOP_PLACE);
        return new Text(Placeholders.fill(words.subject(), values), Placeholders.fill(words.body(), values));
    }

    private Optional<String> saved(String key) {
        return settings.value(key);
    }
}
