package com.javaboard.service.member;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.config.StorageTimeZone;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import com.javaboard.service.system.JobLabel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Purges withdrawn members {@value #DAYS_KEY} days after they withdrew (개인정보처리방침: "탈퇴 후 30일 안에 파기"),
 * once a day, a hundred at a time in the order they withdrew, each in its own transaction
 * ({@link MemberPurgeService#purgeWithdrawnBefore}), so one failure does not hold back the rest: a member that fails is
 * passed over until the next run, and the log names only the member id and the kind of failure. Until then the account cannot sign in and its username, email and
 * nickname stay taken. 0 turns it off (administrators purge by hand on the withdrawn members list).
 */
@Component
public class MemberAutoPurge implements SiteSettingDefinitions {

    public static final String DAYS_KEY = "member.purge_after_days";
    static final int DEFAULT_DAYS = 30;
    static final int MIN_DAYS = 0;
    static final int MAX_DAYS = 3650;
    private static final int BATCH = 100;
    private static final Logger log = LoggerFactory.getLogger(MemberAutoPurge.class);

    private final UserRepository users;
    private final MemberPurgeService purges;
    private final CachedSetting<Integer> days;

    public MemberAutoPurge(UserRepository users, MemberPurgeService purges, SiteSettingRepository settings,
                           @Value("${javaboard.member.settings-cache-ttl:60s}") Duration ttl) {
        this.users = users;
        this.purges = purges;
        this.days = new CachedSetting<>(settings, DAYS_KEY, value -> Optional.of(SiteSettingDefinition
                .clampedNumber(value, MIN_DAYS, MAX_DAYS, DEFAULT_DAYS)), DEFAULT_DAYS, ttl);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.MEMBER;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(SiteSettingDefinition.number(DAYS_KEY, DEFAULT_DAYS, MIN_DAYS, MAX_DAYS,
                "탈퇴한 회원을 완전 삭제하기까지의 날짜 수 (0~3650, 0은 자동 삭제 안 함). 글·댓글의 닉네임은 남음",
                "탈퇴 회원 완전 삭제 기간은 0~3650일 사이의 정수로 입력하세요."));
    }

    public int days() {
        return days.get();
    }

    /** Purges the members due now; returns how many. */
    @JobLabel("탈퇴 회원 완전 삭제")
    @Scheduled(cron = "${javaboard.member.purge-cron:0 20 4 * * *}", zone = "${" + StorageTimeZone.PROPERTY + ":Asia/Seoul}")
    public int purgeDue() {
        int wait = days();
        if (wait <= 0) {
            return 0;
        }
        var before = Instant.now().minus(Duration.ofDays(wait));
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

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        if (DAYS_KEY.equals(event.key())) {
            days.evict();
        }
    }
}
