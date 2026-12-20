package com.javaboard.service.marketing;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.member.MarketingChannel;
import com.javaboard.domain.member.MemberStatus;
import com.javaboard.domain.member.UserConsent;
import com.javaboard.repository.common.NewTransaction;
import com.javaboard.repository.member.UserConsentRepository;
import com.javaboard.service.settings.ServiceTimeZone;
import com.javaboard.service.system.JobLabel;
import jakarta.persistence.criteria.Predicate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * The two-yearly reminder of the marketing consent, which the law asks for: on the {@value #DUE_DAY}th of each month
 * (service time zone) every ACTIVE member whose marketing consent turns two, four, six… years old that month (by the
 * month they last agreed) is reminded once ({@link MarketingConsentReminder}). Runs every day, so a missed
 * {@value #DUE_DAY}th is caught up on the following days of the month; {@code user_consents.noticed_at} keeps a member
 * from being reminded twice. Only while the site asks for the marketing consent. Each member in their own transaction.
 */
@Component
public class MarketingConsentReminders {

    static final int DUE_DAY = 15;
    static final int EVERY_MONTHS = 24;
    /** No consent is older than this. */
    static final YearMonth EARLIEST = YearMonth.of(2000, 1);
    private static final int BATCH = 200;
    private static final Logger log = LoggerFactory.getLogger(MarketingConsentReminders.class);

    private final UserConsentRepository consents;
    private final MarketingConsentReminder reminder;
    private final MarketingSenders senders;
    private final NewTransaction transaction;
    private final ServiceTimeZone serviceTimeZone;

    public MarketingConsentReminders(UserConsentRepository consents, MarketingConsentReminder reminder,
                                     MarketingSenders senders, NewTransaction transaction,
                                     ServiceTimeZone serviceTimeZone) {
        this.consents = consents;
        this.reminder = reminder;
        this.senders = senders;
        this.transaction = transaction;
        this.serviceTimeZone = serviceTimeZone;
    }

    /** Reminds the members due this month; returns how many of each outcome. */
    @JobLabel("마케팅 동의 2년 안내")
    @Scheduled(cron = "${javaboard.marketing.consent-reminder-cron:0 0 10 * * *}", zone = "${" + StorageTimeZone.PROPERTY + ":Asia/Seoul}")
    public Map<MarketingConsentReminder.Outcome, Integer> remindDue() {
        return remindDue(LocalDate.now(serviceTimeZone.zone()));
    }

    /** The same as of {@code today} (its date in the service time zone). */
    public Map<MarketingConsentReminder.Outcome, Integer> remindDue(LocalDate today) {
        var counts = new EnumMap<MarketingConsentReminder.Outcome, Integer>(MarketingConsentReminder.Outcome.class);
        if (today.getDayOfMonth() < DUE_DAY || !senders.consentAsked()) {
            return counts;
        }
        var zone = serviceTimeZone.zone();
        var month = YearMonth.from(today);
        var monthStart = start(month, zone);
        var ranges = agreedMonths(month, zone);
        long afterId = 0;
        while (true) {
            var due = consents.findAll(due(ranges, monthStart, afterId),
                    PageRequest.of(0, BATCH, Sort.by("id.userId"))).getContent();
            for (var consent : due) {
                Long userId = consent.getId().getUserId();
                try {
                    var outcome = transaction.get(() -> reminder.remind(userId, monthStart));
                    counts.merge(outcome, 1, Integer::sum);
                } catch (RuntimeException e) {
                    // Only the kind of failure: the message can hold the member's details.
                    log.warn("Marketing consent reminder for member {} failed: {}", userId, e.getClass().getName());
                }
            }
            if (due.size() < BATCH) {
                if (!counts.isEmpty()) {
                    log.info("Marketing consent reminders for {}: {}", month, counts);
                }
                return counts;
            }
            afterId = due.getLast().getId().getUserId();
        }
    }

    /** The months whose consents turn a multiple of two years old in {@code month}: [start, end) of each. */
    static List<Instant[]> agreedMonths(YearMonth month, ZoneId zone) {
        var ranges = new ArrayList<Instant[]>();
        for (var agreed = month.minusMonths(EVERY_MONTHS); !agreed.isBefore(EARLIEST); agreed = agreed.minusMonths(EVERY_MONTHS)) {
            ranges.add(new Instant[]{start(agreed, zone), start(agreed.plusMonths(1), zone)});
        }
        return ranges;
    }

    private static Instant start(YearMonth month, ZoneId zone) {
        return month.atDay(1).atStartOfDay(zone).toInstant();
    }

    /** ACTIVE members' marketing consents agreed in one of {@code ranges} and not reminded since {@code monthStart}. */
    private static Specification<UserConsent> due(List<Instant[]> ranges, Instant monthStart, long afterId) {
        return (root, query, cb) -> {
            var agreedAt = root.<Instant>get("agreedAt");
            var inRange = new ArrayList<Predicate>();
            for (var range : ranges) {
                inRange.add(cb.and(cb.greaterThanOrEqualTo(agreedAt, range[0]), cb.lessThan(agreedAt, range[1])));
            }
            var noticedAt = root.<Instant>get("noticedAt");
            return cb.and(cb.equal(root.get("id").get("consentType"), MarketingChannel.MARKETING),
                    cb.isTrue(root.get("agreed")),
                    cb.equal(root.get("user").get("status"), MemberStatus.ACTIVE),
                    cb.greaterThan(root.get("id").get("userId"), afterId),
                    cb.or(noticedAt.isNull(), cb.lessThan(noticedAt, monthStart)),
                    inRange.isEmpty() ? cb.disjunction() : cb.or(inRange.toArray(Predicate[]::new)));
        };
    }
}
