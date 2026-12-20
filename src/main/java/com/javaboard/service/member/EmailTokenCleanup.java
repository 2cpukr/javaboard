package com.javaboard.service.member;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.repository.member.EmailVerificationRepository;
import com.javaboard.service.system.JobLabel;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * Drops the one-time links ({@code email_verifications}: the email address they went to and the hash of the link)
 * a day after they expired, every night, for every account (review 04 S04). Before, a row went only when its account
 * asked for a new link of the same kind, so an account that never did kept its address there for good. The day after
 * expiry keeps the counts of today's sends ({@link EmailTokens#KEPT_AFTER_EXPIRY}).
 */
@Component
public class EmailTokenCleanup {

    private final EmailVerificationRepository verifications;

    public EmailTokenCleanup(EmailVerificationRepository verifications) {
        this.verifications = verifications;
    }

    @JobLabel("만료된 메일 인증 기록 지우기")
    @Scheduled(cron = "${javaboard.member.email-token-cleanup-cron:0 50 4 * * *}", zone = "${" + StorageTimeZone.PROPERTY + ":Asia/Seoul}")
    @Transactional
    public void run() {
        removeExpiredBefore(Instant.now().minus(EmailTokens.KEPT_AFTER_EXPIRY));
    }

    /** Drops the rows that expired before {@code before}; returns how many. */
    @Transactional
    public int removeExpiredBefore(Instant before) {
        return verifications.deleteAllExpired(before);
    }
}
