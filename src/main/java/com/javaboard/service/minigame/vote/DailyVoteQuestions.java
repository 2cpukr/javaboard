package com.javaboard.service.minigame.vote;

import com.javaboard.domain.minigame.vote.DailyVote;
import com.javaboard.domain.minigame.vote.DailyVoteQuestion;
import com.javaboard.repository.minigame.vote.DailyVoteQuestionRepository;
import com.javaboard.repository.minigame.vote.DailyVoteRepository;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Optional;

/**
 * The questions hung when no candidate can be, in the order the administrators give them ({@link DailyVoteQuestionDesk}).
 * The first time they are those of the site's file ({@link DailyVoteStock}); at least one always stays, so they are not
 * copied again.
 */
@Component
public class DailyVoteQuestions {

    private final DailyVoteQuestionRepository questions;
    private final DailyVoteRepository votes;
    private final DailyVoteStock stock;
    private final TransactionTemplate transactions;

    public DailyVoteQuestions(DailyVoteQuestionRepository questions, DailyVoteRepository votes, DailyVoteStock stock,
                              TransactionTemplate transactions) {
        this.questions = questions;
        this.votes = votes;
        this.stock = stock;
        this.transactions = transactions;
    }

    /** Before the first vote is hung ({@link DailyVotePicker#purge} listens too). */
    @Order(0)
    @EventListener(ApplicationReadyEvent.class)
    public void copyStock() {
        try {
            transactions.executeWithoutResult(status -> copyOnce());
        } catch (DataIntegrityViolationException copiedByAnotherServer) {
            // The choices are unique: the other server's copy is there.
        }
    }

    /** Those that were hung already count as used. */
    private void copyOnce() {
        if (questions.count() > 0) {
            return;
        }
        var hung = new HashMap<DailyVoteStock.Question, LocalDate>();
        for (DailyVote vote : votes.findAll()) {
            hung.merge(new DailyVoteStock.Question(vote.getChoiceA(), vote.getChoiceB()), vote.getVoteDate(),
                    (one, other) -> one.isAfter(other) ? one : other);
        }
        int position = 0;
        for (var question : stock.questions()) {
            questions.save(new DailyVoteQuestion(question.a(), question.b(), ++position, hung.get(question)));
        }
        questions.flush();
    }

    /** Takes the next one for the vote of that day; empty when all were used. */
    @Transactional(propagation = Propagation.MANDATORY)
    Optional<DailyVoteQuestion> take(LocalDate day) {
        copyOnce();
        var next = questions.findFirstByUsedOnIsNullOrderByPositionAscIdAsc();
        next.ifPresent(question -> questions.use(question.getId(), day));
        return next;
    }

    /** All used and nothing else to hang: they begin again. */
    @Transactional(propagation = Propagation.MANDATORY)
    DailyVoteQuestion takeAgain(LocalDate day) {
        questions.useAllAgain();
        return take(day).orElseThrow();
    }
}
