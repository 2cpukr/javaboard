package com.javaboard.service.member.verification;

import com.javaboard.dto.mail.MailDraftRequest;
import com.javaboard.dto.mail.MailPreview;
import com.javaboard.service.mail.MailAdminService;
import com.javaboard.service.member.MemberMailSettings;
import com.javaboard.service.member.connect.SocialConnectMails;
import com.javaboard.service.member.idle.IdleMemberCleanup;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Map;

/**
 * How one of the members' mails arrives, on 메일 설정: the subject and text now in the boxes (saved or not, under the
 * same rules as saving) with sample values filled in, shown or sent as a test mail. The samples are made up: the
 * links lead nowhere and no code is issued.
 */
@Service
public class MailPreviewService {

    /** The verification mail's id, next to those of {@link MailTemplates.Kind}. */
    public static final String VERIFICATION = "verification";
    private static final String SITE = "https://example.com";

    private final EmailVerificationSettings verification;
    private final MailTemplates templates;
    private final MemberMailSettings mails;
    private final MailAdminService mailAdmin;
    private final DisplayTime displayTime;

    public MailPreviewService(EmailVerificationSettings verification, MailTemplates templates, MemberMailSettings mails,
                              MailAdminService mailAdmin, DisplayTime displayTime) {
        this.verification = verification;
        this.templates = templates;
        this.mails = mails;
        this.mailAdmin = mailAdmin;
        this.displayTime = displayTime;
    }

    /** The filled-in mail; 404 for an unknown mail, 400 on the field that could not be saved. */
    public MailPreview preview(String id, MailDraftRequest draft) {
        var mail = VERIFICATION.equals(id)
                ? verification.mail(MemberMailAdminService.verificationSubject(draft.subject()),
                        MemberMailAdminService.verificationBody(draft.body()), MemberMailAdminService.hours(draft.hours()),
                        SITE + EmailVerificationService.PATH + "?token=example")
                : preview(MemberMailAdminService.kind(id), draft);
        return new MailPreview(mail.subject(), mail.text());
    }

    /** Sends the filled-in mail like the test mail ({@link MailAdminService#sendTest(String, String, String)}). */
    public void send(String id, MailDraftRequest draft) {
        var mail = preview(id, draft);
        mailAdmin.sendTest(draft.to(), mail.subject(), mail.text());
    }

    private MailTemplates.Mail preview(MailTemplates.Kind kind, MailDraftRequest draft) {
        return templates.mail(MemberMailAdminService.subject(kind, draft.subject()),
                MemberMailAdminService.body(kind, draft.body()), samples(kind));
    }

    private Map<String, String> samples(MailTemplates.Kind kind) {
        return switch (kind) {
            case REAUTH -> Map.of(MailTemplates.CODE, "ABCD2345",
                    MailTemplates.MINUTES, String.valueOf(mails.reauthLifetime().toMinutes()));
            case FIND_USERNAME -> Map.of(MailTemplates.USERNAME, "member1", MailTemplates.LOGIN_LINK, SITE + "/login");
            case PASSWORD_RESET -> Map.of(MailTemplates.RESET_LINK, SITE + "/reset-password?token=example",
                    MailTemplates.HOURS, String.valueOf(mails.passwordResetLifetime().toHours()));
            case SOCIAL_CONNECT -> Map.of(MailTemplates.SNS, "네이버", MailTemplates.CONNECT_LINK, SITE + SocialConnectMails.PATH + "?token=example",
                    MailTemplates.HOURS, String.valueOf(SocialConnectMails.LIFETIME.toHours()));
            case IDLE, IDLE_WRITER -> Map.of(MailTemplates.PURGE_DATE, displayTime.formatDate(Instant.now().plus(IdleMemberCleanup.NOTICE)),
                    MailTemplates.LOGIN_LINK, SITE + "/login", MailTemplates.POINTS, "1,250");
        };
    }
}
