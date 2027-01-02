package com.javaboard.service.member;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.config.StorageTimeZone;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.service.settings.PeriodSetting;
import com.javaboard.service.settings.PeriodText;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import com.javaboard.service.system.JobLabel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.Period;
import java.util.List;

/**
 * Purges withdrawn members once {@value #DAYS_KEY} has passed since they withdrew (개인정보처리방침: "탈퇴 후 30일 안에 파기"),
 * once a day, a hundred at a time in the order they withdrew, each in its own transaction
 * ({@link MemberPurgeService#purgeWithdrawnBefore}), so one failure does not hold back the rest: a member that fails is
 * passed over until the next run, and the log names only the member id and the kind of failure. Until then the account cannot sign in and its username, email and
 * nickname stay taken. 0 turns it off (administrators purge by hand on the withdrawn members list).
 */
@Component
public class MemberAutoPurge implements SiteSettingDefinitions {

    public static final String DAYS_KEY = "member.purge_after_days";
    private static final int BATCH = 100;
    private static final Logger log = LoggerFactory.getLogger(MemberAutoPurge.class);
    private static final PeriodSetting WAIT = new PeriodSetting(DAYS_KEY, Period.ofDays(30), 0, 3650);

    private final UserRepository users;
    private final MemberPurgeService purges;
    private final CachedSetting<Period> wait;

    public MemberAutoPurge(UserRepository users, MemberPurgeService purges, SettingCache settings) {
        this.users = users;
        this.purges = purges;
        this.wait = settings.period(WAIT);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.MEMBER;
    }

    /** What is deleted does not come back. */
    @Override
    public boolean superAdminOnly(String key) {
        return true;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(WAIT.definition(
                "탈퇴한 회원을 완전 삭제하기까지의 기간 (10년까지, 0은 자동 삭제 안 함). 글·댓글의 닉네임은 남음",
                "탈퇴 회원 완전 삭제 기간은 0 또는 10년까지의 정수로 입력하세요."));
    }

    /** From withdrawing to being purged; zero: never by itself. */
    public Period period() {
        return wait.get();
    }

    /** For administrators: how long a withdrawn member's username and email stay taken. */
    public String untilPurged() {
        var wait = period();
        return !wait.isZero()
                ? "%s 뒤 저절로 완전 삭제됩니다. 그때까지 같은 아이디·이메일로 다시 가입할 수 없습니다.".formatted(PeriodText.text(wait))
                : "저절로 완전 삭제되지 않습니다. 완전 삭제할 때까지 같은 아이디·이메일로 다시 가입할 수 없습니다.";
    }

    /** Purges the members due now; returns how many. */
    @JobLabel("탈퇴 회원 완전 삭제")
    @Scheduled(cron = "${javaboard.member.purge-cron:0 20 4 * * *}", zone = "${" + StorageTimeZone.PROPERTY + ":Asia/Seoul}")
    public int purgeDue() {
        var wait = period();
        if (wait.isZero()) {
            return 0;
        }
        var before = PeriodText.before(Instant.now(), wait);
        var afterAt = Instant.EPOCH;
        long afterId = 0;
        int purged = 0;
        int failed = 0;
        while (true) {
            // Read on from the last member seen, so members that fail are tried once a run (again tomorrow) and never
            // hold back the ones after them.
            var due = users.findPurgeDue(before, afterAt, afterId, PageRequest.of(0, BATCH));
            for (var member : due) {
                try {
                    if (purges.purgeWithdrawnBefore(member.id(), before)) {
                        purged++;
                    }
                } catch (RuntimeException e) {
                    failed++;
                    // Only the kind of failure: a database error's message can hold the member's email or nickname.
                    log.warn("Purging withdrawn member {} failed: {}", member.id(), e.getClass().getName());
                }
            }
            if (due.size() < BATCH) {
                if (failed > 0) {
                    log.warn("Purged {} withdrawn members, {} failed (tried again on the next run)", purged, failed);
                }
                return purged;
            }
            var last = due.getLast();
            afterAt = last.withdrawnAt();
            afterId = last.id();
        }
    }
}
