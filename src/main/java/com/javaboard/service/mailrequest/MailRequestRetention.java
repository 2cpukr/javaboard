package com.javaboard.service.mailrequest;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.dto.common.DateRange;
import com.javaboard.service.partition.LogRetention;
import com.javaboard.service.partition.RetainedLogs;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;

/**
 * Keeps the mail request records ({@code mail_request_logs}) for {@value #KEY} months (24 by default, 사용자 결정
 * 2026-12-23); older monthly partitions are dropped on the 15th with the other logs.
 */
@Component
public class MailRequestRetention implements RetainedLogs {

    public static final String KEY = "log.mail_request_retention_months";
    private static final int DEFAULT_DAYS = 7;

    @Override
    public List<Period> retainedLogs() {
        return List.of(new Period(KEY, List.of("mail_request_logs"), DEFAULT_MONTHS, EVIDENCE_MONTHS,
                "메일 요청 기록(이메일 인증·본인 확인·아이디 찾기·비밀번호 재설정)을 보관할 개월 수 (12~120)"));
    }

    /** The period a screen was asked for as {@link DateRange#within}: the last {@value #DEFAULT_DAYS} days by default, up to all that is kept. */
    static DateRange range(LogRetention retention, StorageTimeZone storageTimeZone, LocalDate from, LocalDate to) {
        var today = LocalDate.now(storageTimeZone.zone());
        return DateRange.within(retention.oldestKept(KEY, today), today, from, to, DEFAULT_DAYS);
    }
}
