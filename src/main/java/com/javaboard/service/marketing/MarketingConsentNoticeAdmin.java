package com.javaboard.service.marketing;

import com.javaboard.exception.BusinessException;
import com.javaboard.service.member.verification.EmailVerificationSettings;
import com.javaboard.service.settings.SettingChanges;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Saving the words of the two-yearly marketing consent reminder ({@link MarketingConsentNotice}) from the mailing screen. */
@Service
public class MarketingConsentNoticeAdmin {

    private final MarketingConsentNotice notice;
    private final SettingChanges changes;

    public MarketingConsentNoticeAdmin(MarketingConsentNotice notice, SettingChanges changes) {
        this.notice = notice;
        this.changes = changes;
    }

    /** Saves the title and text (400 naming the field when one is refused; audited as a setting change, only what changed). */
    @Transactional
    public void save(String subject, String body) {
        var line = EmailVerificationSettings.subject(subject).orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST,
                "subject", EmailVerificationSettings.INVALID_SUBJECT));
        var text = MarketingConsentNotice.body(body).orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST,
                "body", MarketingConsentNotice.INVALID_BODY));
        changes.saveIfChanged(MarketingConsentNotice.SUBJECT_KEY, notice.subject(), line, "STRING");
        changes.saveIfChanged(MarketingConsentNotice.BODY_KEY, notice.body(), text, "STRING");
    }
}
