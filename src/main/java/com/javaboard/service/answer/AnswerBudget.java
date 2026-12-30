package com.javaboard.service.answer;

import com.javaboard.domain.answer.AnswerUse;
import com.javaboard.repository.answer.AnswerUseRepository;
import com.javaboard.repository.common.NewTransaction;
import com.javaboard.service.member.MemberRecords;
import com.javaboard.service.settings.DisplayTime;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/** The day's answers of each member and of all together ({@link AnswerSettings}), counted for all servers. */
@Component
class AnswerBudget {

    private final AnswerUseRepository uses;
    private final AnswerSettings settings;
    private final MemberRecords members;
    private final DisplayTime displayTime;
    private final NewTransaction transaction;

    AnswerBudget(AnswerUseRepository uses, AnswerSettings settings, MemberRecords members, DisplayTime displayTime,
                 NewTransaction transaction) {
        this.uses = uses;
        this.settings = settings;
        this.members = members;
        this.displayTime = displayTime;
        this.transaction = transaction;
    }

    /** How many the member may still ask for today. */
    int left(Long memberId) {
        return Math.max(0, settings.memberLimit() - uses.asked(memberId, today()).orElse(0));
    }

    /** Whether all members together have had the day's answers. Two at the same moment may go one over. */
    boolean usedUp() {
        return usedToday() >= settings.siteLimit();
    }

    long usedToday() {
        return uses.askedByAll(today());
    }

    /** Takes one of the member's answers of the day; {@code false} when none is left. */
    boolean take(Long memberId) {
        var day = today();
        if (counted(memberId, day)) {
            return true;
        }
        if (uses.existsByUser_Id(memberId)) {
            return false;
        }
        try {
            transaction.run(() -> uses.save(new AnswerUse(members.reference(memberId), day)));
        } catch (DataIntegrityViolationException e) {
            // Another request of theirs made the row meanwhile.
        }
        return counted(memberId, day);
    }

    /** The one just taken brought no answer. */
    void giveBack(Long memberId) {
        transaction.run(() -> uses.giveBack(memberId, today()));
    }

    private boolean counted(Long memberId, LocalDate day) {
        return transaction.get(() -> uses.take(memberId, day, settings.memberLimit())) > 0;
    }

    private LocalDate today() {
        return LocalDate.parse(displayTime.today());
    }
}
