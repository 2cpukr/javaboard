package com.javaboard.service.adcheck;

import com.javaboard.domain.adcheck.AdCheckDay;
import com.javaboard.repository.adcheck.AdCheckDayRepository;
import com.javaboard.repository.common.NewTransaction;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;

/** The day's limit of posts and comments an AI is asked about ({@link AdCheckSettings#dailyLimit}), counted for all servers together. */
@Component
class AdCheckBudget {

    private final AdCheckDayRepository days;
    private final AdCheckSettings settings;
    private final DisplayTime displayTime;
    private final NewTransaction transaction;
    private volatile LocalDate refusedOn;

    AdCheckBudget(AdCheckDayRepository days, AdCheckSettings settings, DisplayTime displayTime, NewTransaction transaction) {
        this.days = days;
        this.settings = settings;
        this.displayTime = displayTime;
        this.transaction = transaction;
    }

    /** Takes one of the day's questions; {@code false} when none is left. */
    boolean take() {
        return take(settings.dailyLimit());
    }

    /**
     * Takes one for something that has waited, only of what new posts have not needed so far: by noon half of the day's
     * limit may be used up, so the other half stays for the posts still to come, and by midnight all of it.
     */
    boolean takeSpare() {
        return take(spare(settings.dailyLimit(), Duration.between(displayTime.startOf(today()), Instant.now())));
    }

    static int spare(int limit, Duration sinceMidnight) {
        return (int) Math.clamp(Math.ceilDiv(limit * sinceMidnight.toSeconds(), Duration.ofDays(1).toSeconds()), 1, limit);
    }

    /** Whether this server has not said yet today that the limit is reached. */
    synchronized boolean firstRefusalToday() {
        var day = today();
        boolean first = !day.equals(refusedOn);
        refusedOn = day;
        return first;
    }

    private boolean take(int limit) {
        var day = today();
        if (counted(day, limit)) {
            return true;
        }
        if (days.findByCheckDate(day).isPresent()) {
            return false;
        }
        try {
            transaction.run(() -> days.save(new AdCheckDay(day)));
        } catch (DataIntegrityViolationException e) {
            // Another server made the day's row meanwhile.
        }
        return counted(day, limit);
    }

    private boolean counted(LocalDate day, int limit) {
        return transaction.get(() -> days.take(day, limit)) > 0;
    }

    /** Puts one back: no AI answered, and it is asked about again later. */
    void giveBack() {
        transaction.run(() -> days.giveBack(today()));
    }

    int usedToday() {
        return days.findByCheckDate(today()).map(AdCheckDay::getAsked).orElse(0);
    }

    private LocalDate today() {
        return LocalDate.parse(displayTime.today());
    }
}
