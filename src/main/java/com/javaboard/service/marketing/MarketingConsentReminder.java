package com.javaboard.service.marketing;

import com.javaboard.domain.member.MarketingChannel;
import com.javaboard.domain.member.UserConsent;
import com.javaboard.domain.notification.NotificationType;
import com.javaboard.repository.member.UserConsentRepository;
import com.javaboard.service.member.MemberConsentService;
import com.javaboard.service.message.MessageService;
import com.javaboard.service.notification.NotificationService;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The two-yearly reminder of the marketing consent for one member ({@link MarketingConsentReminders} finds who is due):
 * by notification when the member chose notifications, otherwise by a message from the site when they chose messages,
 * never by email or SMS. A member who chose neither has the consent withdrawn instead
 * ({@link MemberConsentService#withdrawMarketingUnreachable}). Either way the consent is marked noticed this month. The
 * notification leads to {@value #PAGE}, which shows the reminder's text ({@link #text}).
 */
@Component
public class MarketingConsentReminder {

    /** The member's page with the reminder's text. */
    public static final String PAGE = "/my/marketing-notice";

    /** What happened to one member. */
    public enum Outcome { NOTIFIED, MESSAGED, WITHDRAWN, SKIPPED }

    private final UserConsentRepository consents;
    private final MarketingConsentNotice notice;
    private final NotificationService notifications;
    private final MessageService messages;
    private final MemberConsentService memberConsents;
    private final DisplayTime displayTime;

    public MarketingConsentReminder(UserConsentRepository consents, MarketingConsentNotice notice,
                                    NotificationService notifications, MessageService messages,
                                    MemberConsentService memberConsents, DisplayTime displayTime) {
        this.consents = consents;
        this.notice = notice;
        this.notifications = notifications;
        this.messages = messages;
        this.memberConsents = memberConsents;
        this.displayTime = displayTime;
    }

    /** Reminds the member unless they withdrew or were already reminded since {@code monthStart}; in the caller's transaction. */
    @Transactional(propagation = Propagation.MANDATORY)
    public Outcome remind(Long userId, Instant monthStart) {
        // Locked: when two servers run the job at once, the second waits and finds the member reminded.
        var stored = byType(consents.findLockedByUserId(userId));
        var marketing = stored.get(MarketingChannel.MARKETING);
        if (!agreed(marketing) || (marketing.getNoticedAt() != null && !marketing.getNoticedAt().isBefore(monthStart))) {
            return Outcome.SKIPPED;
        }
        var now = Instant.now();
        Outcome outcome;
        if (agreed(stored.get(MarketingChannel.NOTIFICATION.consentType()))) {
            notifications.notify(userId, NotificationType.MARKETING_CONSENT, null, userId, PAGE, text(stored).subject());
            outcome = Outcome.NOTIFIED;
        } else if (agreed(stored.get(MarketingChannel.MESSAGE.consentType()))) {
            var text = text(stored);
            messages.sendFromSite(userId, text.subject(), text.body(), null);
            outcome = Outcome.MESSAGED;
        } else {
            memberConsents.withdrawMarketingUnreachable(userId);
            outcome = Outcome.WITHDRAWN;
        }
        marketing.noticed(now);
        return outcome;
    }

    /** The reminder as the member reads it now, or empty when they do not agree to marketing any more. */
    @Transactional(readOnly = true)
    public Optional<MarketingConsentNotice.Text> text(Long userId) {
        var stored = stored(userId);
        return agreed(stored.get(MarketingChannel.MARKETING)) ? Optional.of(text(stored)) : Optional.empty();
    }

    private MarketingConsentNotice.Text text(Map<String, UserConsent> stored) {
        var channels = Arrays.stream(MarketingChannel.values()).filter(channel -> agreed(stored.get(channel.consentType())))
                .map(MarketingChannel::label).collect(Collectors.joining(", "));
        return notice.fill(displayTime.formatDate(stored.get(MarketingChannel.MARKETING).getAgreedAt()),
                channels.isEmpty() ? "없음" : channels);
    }

    private Map<String, UserConsent> stored(Long userId) {
        return byType(consents.findByUserId(userId));
    }

    private static Map<String, UserConsent> byType(List<UserConsent> consents) {
        return consents.stream()
                .collect(Collectors.toMap(consent -> consent.getId().getConsentType(), Function.identity()));
    }

    private static boolean agreed(UserConsent consent) {
        return consent != null && Boolean.TRUE.equals(consent.getAgreed());
    }
}
