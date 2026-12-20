package com.javaboard.service.member;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.repository.member.UserProfileRepository;
import com.javaboard.repository.member.UserRepository;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.member.verification.EmailVerificationService;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SettingGroups;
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
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Cancels sign-ups never finished: members at level 1 with an email who have not verified any email {@value #DAYS_KEY} days after
 * joining, while sign-up email verification is on and mail works ({@link EmailVerificationService#active}). They are
 * purged like withdrawn members, nickname included ({@link MemberPurgeService#cancelUnverified}), once a day, a hundred
 * at a time, each in its own transaction. 0 turns it off. A member who verified once and then changed the email is
 * never cancelled ({@code email_verified_at} stays).
 */
@Component
public class UnverifiedMemberCleanup implements SiteSettingDefinitions {

    public static final String DAYS_KEY = "member.unverified_purge_days";
    static final int DEFAULT_DAYS = 30;
    static final int MIN_DAYS = 0;
    static final int MAX_DAYS = 3650;
    private static final int BATCH = 100;
    private static final Logger log = LoggerFactory.getLogger(UnverifiedMemberCleanup.class);

    private final UserRepository users;
    private final UserProfileRepository profiles;
    private final MemberPurgeService purges;
    private final EmailVerificationService verification;
    private final CachedSetting<Integer> days;

    public UnverifiedMemberCleanup(UserRepository users, UserProfileRepository profiles, MemberPurgeService purges,
                                   EmailVerificationService verification, SiteSettingRepository settings,
                                   @Value("${javaboard.member.settings-cache-ttl:60s}") Duration ttl) {
        this.users = users;
        this.profiles = profiles;
        this.purges = purges;
        this.verification = verification;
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
                "가입 이메일 인증을 이 날 수가 지나도록 하지 않은 새 회원은 가입 취소(완전 삭제, 닉네임도 풀림). "
                        + "0이면 지우지 않음. 가입 이메일 인증이 켜져 있을 때만 (0~3650, 기본 30)",
                "인증 안 한 회원 정리 기간은 0~3650일 사이의 정수로 입력하세요."));
    }

    /** The days a new member has to verify, or empty when sign-ups are not cancelled. */
    public Optional<Integer> days() {
        int wait = days.get();
        return wait > 0 && verification.active() ? Optional.of(wait) : Optional.empty();
    }

    /** When the member's sign-up will be cancelled if still not verified; empty when it will not be. */
    @Transactional(readOnly = true)
    public Optional<Instant> cancelsAt(Long userId) {
        return days().flatMap(wait -> users.findById(userId)
                .filter(user -> user.getMemberLevel() == 1 && user.getPurgedAt() == null)
                .filter(user -> profiles.findById(userId).map(profile -> profile.getEmail() != null && !Boolean.TRUE.equals(profile.getEmailVerified())
                        && profile.getEmailVerifiedAt() == null).orElse(false))
                .map(user -> user.getCreatedAt().plus(Duration.ofDays(wait))));
    }

    /** Cancels the sign-ups due now; returns how many. */
    @JobLabel("인증 안 한 회원 가입 취소")
    @Scheduled(cron = "${javaboard.member.unverified-purge-cron:0 25 4 * * *}", zone = "${" + StorageTimeZone.PROPERTY + ":Asia/Seoul}")
    public int cancelDue() {
        var wait = days();
        if (wait.isEmpty()) {
            return 0;
        }
        var before = Instant.now().minus(Duration.ofDays(wait.get()));
        long afterId = 0;
        int cancelled = 0;
        int failed = 0;
        while (true) {
            var due = users.findUnverifiedSince(before, afterId, PageRequest.of(0, BATCH));
            for (var id : due) {
                try {
                    if (purges.cancelUnverified(id, before)) {
                        cancelled++;
                    }
                } catch (RuntimeException e) {
                    failed++;
                    // Only the kind of failure: a database error's message can hold the member's email or nickname.
                    log.warn("Cancelling unverified member {} failed: {}", id, e.getClass().getName());
                }
            }
            if (due.size() < BATCH) {
                if (failed > 0) {
                    log.warn("Cancelled {} unverified sign-ups, {} failed (tried again on the next run)", cancelled, failed);
                }
                return cancelled;
            }
            afterId = due.getLast();
        }
    }

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        if (DAYS_KEY.equals(event.key())) {
            days.evict();
        }
    }
}
