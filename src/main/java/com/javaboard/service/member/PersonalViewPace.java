package com.javaboard.service.member;

import com.javaboard.exception.BusinessException;
import com.javaboard.repository.audit.TargetLastSeen;
import com.javaboard.service.settings.DisplayTime;
import com.javaboard.service.system.AdminAlerts;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * How many people's hidden details one account may see whole within an hour and within 24 hours: a stolen account could
 * otherwise read them all in seconds. Counted from the audit rows each sight leaves, so a restart or another server
 * does not start it over; seeing the same one again within the period takes nothing. Going over refuses that sight only
 * (429) and raises the admin alert {@value #KIND} naming the account. Used for members ({@link MemberInfoViewLimit})
 * and for inquiries (service/board/inquiry/InquiryViewLimit), each counted by itself.
 */
@Component
public class PersonalViewPace {

    public static final String KIND = "MEMBER_INFO_VIEW_LIMIT";
    /** One account's going over the same period is alerted at most this often by this server. */
    static final Duration ALERT_GAP = Duration.ofMinutes(10);

    /**
     * What is seen, in words.
     *
     * @param key     starts the alert's key, "" or ending in {@code -}
     * @param rule    how the refusal starts, before the limit ("회원 정보는 관리자마다")
     * @param unit    what is counted ("명")
     * @param name    what the limit is called in the alert ("회원 정보 조회")
     * @param advice  what to do, ending the alert
     */
    public record Subject(String key, String rule, String unit, String name, String advice) {
    }

    /** How many within an hour and within a day. */
    public record Most(int perHour, int perDay) {

        /** "1시간 30명" and "하루 240명". */
        public List<String> texts(Subject subject) {
            return List.of(hour().text(subject), day().text(subject));
        }

        private Period hour() {
            return new Period("hour", "1시간", Duration.ofHours(1), perHour);
        }

        private Period day() {
            return new Period("day", "하루", Duration.ofDays(1), perDay);
        }
    }

    private record Period(String key, String name, Duration length, int most) {

        String text(Subject subject) {
            return name + " " + String.format("%,d", most) + subject.unit();
        }
    }

    /** The refusal, carrying what {@link #tell} alerts of once the refused transaction has ended. */
    public static final class Exceeded extends BusinessException {

        private final Subject subject;
        private final String key;
        private final String username;
        private final String limit;

        private Exceeded(Subject subject, Period period, Long accountId, String username, String again) {
            super(HttpStatus.TOO_MANY_REQUESTS, subject.rule() + " " + period.text(subject) + "까지 볼 수 있습니다. "
                    + again + "부터 다시 볼 수 있습니다.");
            this.subject = subject;
            this.key = subject.key() + period.key() + ":" + accountId;
            this.username = username;
            this.limit = period.text(subject);
        }
    }

    private final AdminAlerts alerts;
    private final DisplayTime displayTime;
    private final Map<String, Instant> told = new ConcurrentHashMap<>();

    public PersonalViewPace(AdminAlerts alerts, DisplayTime displayTime) {
        this.alerts = alerts;
        this.displayTime = displayTime;
    }

    /**
     * Refuses (429) when the account has seen as many others as one of the periods allows. The caller holds the
     * account's row, and writes the audit row counted next time, in the same transaction: requests sent at the same
     * moment then wait for each other instead of all counting the same.
     *
     * @param seen what the account saw since a time, from the audit log
     */
    public void check(Subject subject, Most most, Long accountId, String username, Object target,
                      Function<Instant, List<TargetLastSeen>> seen) {
        var now = Instant.now();
        var today = seen.apply(now.minus(most.day().length()));
        // The day first: when both are used up, its wait is the longer one.
        for (var period : List.of(most.day(), most.hour())) {
            var since = now.minus(period.length());
            var within = today.stream().filter(one -> !one.getLastSeen().isBefore(since)).toList();
            if (within.size() < period.most()
                    || within.stream().anyMatch(one -> one.getTargetId().equals(String.valueOf(target)))) {
                continue;
            }
            // There is room again when all but most - 1 of them have left the period.
            var frees = within.stream().map(TargetLastSeen::getLastSeen).sorted()
                    .skip(within.size() - period.most()).findFirst().orElse(now).plus(period.length());
            throw new Exceeded(subject, period, accountId, username, displayTime.formatMinutes(frees.plusSeconds(59)));
        }
    }

    /** Alerts administrators of a refusal. Called after its transaction, so the alert is kept and no lock is held. */
    public void tell(Exceeded refusal) {
        var now = Instant.now();
        var due = new boolean[1];
        told.compute(refusal.key, (key, last) -> {
            due[0] = last == null || !last.plus(ALERT_GAP).isAfter(now);
            return due[0] ? now : last;
        });
        if (due[0]) {
            var name = refusal.subject.name();
            alerts.raise(KIND, refusal.key, name + " 한도 넘음 (" + refusal.username + ")",
                    refusal.username + " 계정이 " + name + " 한도(" + refusal.limit + ")를 넘겨 " + name + "가 막혔습니다. "
                            + refusal.subject.advice());
        }
    }
}
