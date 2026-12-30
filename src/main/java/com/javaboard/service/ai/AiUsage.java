package com.javaboard.service.ai;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.ai.AiUsageDay;
import com.javaboard.dto.ai.AiUsageView;
import com.javaboard.dto.common.DateRange;
import com.javaboard.repository.ai.AiUsageDayRepository;
import com.javaboard.repository.common.NewTransaction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

/**
 * How often each AI was asked, the tokens and the estimated cost ({@link AiPrices}, at the price of that moment), added up
 * by day ({@code ai_usage_days}); a day has a row for each AI asked, so the sums are kept for good. Shown on the admin
 * screen AI 사용 통계 (menu {@value #MENU}).
 */
@Service
public class AiUsage {

    public static final String MENU = "ai-usage";
    static final int DEFAULT_DAYS = 30;
    static final int MAX_DAYS = 366;
    private static final Logger log = LoggerFactory.getLogger(AiUsage.class);

    private final AiUsageDayRepository days;
    private final AiPrices prices;
    private final NewTransaction transaction;
    private final StorageTimeZone storageTimeZone;

    public AiUsage(AiUsageDayRepository days, AiPrices prices, NewTransaction transaction, StorageTimeZone storageTimeZone) {
        this.days = days;
        this.prices = prices;
        this.transaction = transaction;
        this.storageTimeZone = storageTimeZone;
    }

    void answered(String ai, AiAnswer answer) {
        add(ai, 0, answer.inputTokens(), answer.outputTokens(), prices.micros(ai, answer.inputTokens(), answer.outputTokens()));
    }

    /** A call to an AI whose price {@link AiPrices} does not keep. */
    void counted(String ai, long inputTokens, long costMicros) {
        add(ai, 0, inputTokens, 0, costMicros);
    }

    void failed(String ai) {
        add(ai, 1, 0, 0, 0);
    }

    /** An answer already paid for is not lost because it could not be counted. */
    private void add(String ai, int failures, long input, long output, long cost) {
        try {
            var day = LocalDate.now(storageTimeZone.zone());
            if (!added(day, ai, failures, input, output, cost)) {
                try {
                    transaction.run(() -> days.save(new AiUsageDay(day, ai)));
                } catch (DataIntegrityViolationException e) {
                    // The day's first two calls came at once: the other made the row.
                    log.debug("The day's row of {} was made meanwhile", ai);
                }
                added(day, ai, failures, input, output, cost);
            }
        } catch (DataAccessException e) {
            log.warn("A call to {} was not counted: {}", ai, e.getClass().getSimpleName());
        }
    }

    private boolean added(LocalDate day, String ai, int failures, long input, long output, long cost) {
        return transaction.get(() -> days.add(day, ai, failures, input, output, cost)) > 0;
    }

    /** The period asked for, as {@link DateRange#of}: the last {@value #DEFAULT_DAYS} days unless given. */
    public DateRange period(LocalDate from, LocalDate to) {
        return DateRange.of(from, to, LocalDate.now(storageTimeZone.zone()), DEFAULT_DAYS, MAX_DAYS);
    }

    @Transactional(readOnly = true)
    public AiUsageView view(DateRange period) {
        return AiUsageView.of(days.findByUsageDateBetweenOrderByUsageDateDescIdAsc(period.from(), period.to()), AiChat::nameOf);
    }
}
