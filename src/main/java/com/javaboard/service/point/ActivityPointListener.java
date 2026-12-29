package com.javaboard.service.point;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.point.PointReason;
import com.javaboard.repository.point.PointHistoryRepository;
import com.javaboard.service.member.MemberSignedInEvent;
import com.javaboard.service.message.MessageSentEvent;
import com.javaboard.service.restriction.SiteRestrictions;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.LocalDate;

/**
 * Everyday points: signing in (once per day of the storage time zone, administrator accounts too; after the sign-in is recorded,
 * in a transaction of its own, so a failure never blocks signing in) and sending a message (per receiver; earned
 * never for messages to oneself and only for the first {@code point.message_daily_limit} a day, while a negative score
 * is charged for every message, to oneself too, and refused when the member cannot pay, which stops the message). Off
 * with the point system; signing in earns nothing while the site is read-only.
 */
@Component
public class ActivityPointListener {

    private static final Logger log = LoggerFactory.getLogger(ActivityPointListener.class);

    private final PointLedger ledger;
    private final PointSettings settings;
    private final PointHistoryRepository histories;
    private final StorageTimeZone storageTimeZone;
    private final SiteRestrictions restrictions;

    public ActivityPointListener(PointLedger ledger, PointSettings settings, PointHistoryRepository histories,
                                 StorageTimeZone storageTimeZone, SiteRestrictions restrictions) {
        this.restrictions = restrictions;
        this.ledger = ledger;
        this.settings = settings;
        this.histories = histories;
        this.storageTimeZone = storageTimeZone;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onSignedIn(MemberSignedInEvent event) {
        try {
            if (!settings.enabled() || restrictions.readOnly()) {
                return;
            }
            ledger.apply(PointChange.once(event.userId(), settings.login(), PointReason.LOGIN,
                    LocalDate.now(storageTimeZone.zone()).toString(), null));
        } catch (RuntimeException exception) {
            log.warn("Sign-in points were not given: {}", exception.getClass().getSimpleName());
        }
    }

    @EventListener
    public void onMessageSent(MessageSentEvent event) {
        int points = settings.enabled() ? settings.messageSend() : 0;
        if (points == 0 || event.senderId() == null) {
            return;
        }
        if (points > 0) {
            if (event.senderId().equals(event.receiverId())) {
                return;
            }
            var zone = storageTimeZone.zone();
            var today = LocalDate.now(zone).atStartOfDay(zone).toInstant();
            if (histories.countSince(event.senderId(), PointReason.MESSAGE_SEND.name(), today) >= settings.messageDailyLimit()) {
                return;
            }
        }
        ledger.apply(PointChange.once(event.senderId(), points, PointReason.MESSAGE_SEND,
                String.valueOf(event.messageId()), null).payable());
    }
}
