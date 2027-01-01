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

/** Saving and previewing the words of the two-yearly marketing consent reminder ({@link MarketingConsentNotice}) from the mailing screen. */
@Service
public class MarketingConsentNoticeAdmin {

    private final MarketingConsentNotice notice;
    private final SettingChanges changes;
    private final ServiceTimeZone serviceTimeZone;

    public MarketingConsentNoticeAdmin(MarketingConsentNotice notice, SettingChanges changes,
                                       ServiceTimeZone serviceTimeZone) {
        this.serviceTimeZone = serviceTimeZone;
        this.notice = notice;
        this.changes = changes;
    }

    /** Saves the title and text (400 naming the field when one is refused; audited as a setting change, only what changed). */
    @Transactional
    public void save(String subject, String body) {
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
