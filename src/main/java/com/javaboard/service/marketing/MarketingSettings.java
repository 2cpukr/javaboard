package com.javaboard.service.marketing;

import com.javaboard.domain.member.MarketingChannel;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.common.Placeholders;
import com.javaboard.service.member.verification.EmailVerificationSettings;
import com.javaboard.service.settings.ServiceTimeZone;
import com.javaboard.service.settings.SettingChanges;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

/**
 * What the settings dialog of the mailing screen holds: the common footer ({@link MarketingFooter}) and the words of the two-yearly
 * marketing consent reminder ({@link MarketingConsentNotice}), saved together, and a preview of the reminder.
 */
@Service
public class MarketingSettings {

    private final MarketingFooter footer;
    private final MarketingConsentNotice notice;
    private final SettingChanges changes;
    private final ServiceTimeZone serviceTimeZone;

    public MarketingSettings(MarketingFooter footer, MarketingConsentNotice notice, SettingChanges changes,
                             ServiceTimeZone serviceTimeZone) {
        this.serviceTimeZone = serviceTimeZone;
        this.footer = footer;
        this.notice = notice;
        this.changes = changes;
    }

    public record Values(String footer, String subject, String body) {
    }

    @Transactional(readOnly = true)
    public Values values() {
        return new Values(footer.text(), notice.subject(), notice.body());
    }

    /** Saves all of them, or none (400 naming the field) when one is refused; audited as setting changes, only what changed. */
    @Transactional
    public void save(Values values) {
        var under = values.footer() == null ? "" : values.footer().strip();
        if (under.length() > MarketingFooter.MAX_LENGTH) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "footer",
                    "공통 문구는 " + MarketingFooter.MAX_LENGTH + "자 이하로 입력하세요.");
        }
        changes.saveIfChanged(MarketingFooter.KEY, footer.text(), under);
        save(values.subject(), values.body());
    }

    private void save(String subject, String body) {
        var words = checked(subject, body);
        changes.saveIfChanged(MarketingConsentNotice.SUBJECT_KEY, notice.subject(), words.subject());
        changes.saveIfChanged(MarketingConsentNotice.BODY_KEY, notice.body(), words.body());
    }

    /**
     * The reminder with these words, saved or not (refused like {@link #save}), as a member who agreed two years ago
     * today and chose notifications and messages would read it.
     */
    @Transactional(readOnly = true)
    public MarketingConsentNotice.Text preview(String subject, String body) {
        var agreedOn = LocalDate.now(serviceTimeZone.zone()).minusMonths(MarketingConsentReminders.EVERY_MONTHS);
        return notice.fill(checked(subject, body), agreedOn.toString(),
                MarketingChannel.NOTIFICATION.label() + ", " + MarketingChannel.MESSAGE.label());
    }

    private static MarketingConsentNotice.Text checked(String subject, String body) {
        var line = EmailVerificationSettings.subject(subject).orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST,
                "subject", EmailVerificationSettings.INVALID_SUBJECT));
        var text = MarketingConsentNotice.body(body).orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST,
                "body", MarketingConsentNotice.INVALID_BODY));
        return new MarketingConsentNotice.Text(Placeholders.requireKnown("subject", line, MarketingConsentNotice.PLACEHOLDERS),
                Placeholders.requireKnown("body", text, MarketingConsentNotice.PLACEHOLDERS));
    }
}
