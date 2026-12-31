package com.javaboard.service.adcheck;

import com.javaboard.domain.adcheck.AdCheckDay;
import com.javaboard.repository.adcheck.AdCheckDayRepository;
import com.javaboard.repository.common.NewTransaction;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/** The day's limit of posts an AI is asked about ({@link AdCheckSettings#dailyLimit}), counted for all servers together. */
@Component
class AdCheckBudget {

    private final AdCheckDayRepository days;
    private final AdCheckSettings settings;
    private final DisplayTime displayTime;
    private final NewTransaction transaction;

    AdCheckBudget(AdCheckDayRepository days, AdCheckSettings settings, DisplayTime displayTime, NewTransaction transaction) {
        this.days = days;
        this.settings = settings;
        this.displayTime = displayTime;
        this.transaction = transaction;
    }

    /** Takes one of the day's questions; {@code false} when none is left. */
    boolean take() {
        var day = today();
        if (counted(day)) {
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
        return counted(day);
    }

    private boolean counted(LocalDate day) {
        return transaction.get(() -> days.take(day, settings.dailyLimit())) > 0;
    }

    /** Puts one back: no AI answered, and the post is asked about again later. */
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
