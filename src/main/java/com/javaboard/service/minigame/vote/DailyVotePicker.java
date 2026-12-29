package com.javaboard.service.minigame.vote;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.minigame.vote.DailyVote;
import com.javaboard.domain.minigame.vote.DailyVoteCandidate;
import com.javaboard.domain.minigame.vote.DailyVoteCandidate.Status;
import com.javaboard.domain.minigame.vote.DailyVoteMark.Kind;
import com.javaboard.repository.minigame.vote.DailyVoteBallotRepository;
import com.javaboard.repository.minigame.vote.DailyVoteCandidateRepository;
import com.javaboard.repository.minigame.vote.DailyVoteMarkRepository;
import com.javaboard.repository.minigame.vote.DailyVoteRepository;
import com.javaboard.service.restriction.SiteRestrictions;
import com.javaboard.service.system.JobLabel;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Limit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

/**
 * Hangs a vote for {@link DailyVoteSettings#days} days (storage time zone); the next one follows by itself just after
 * midnight, or when the first reader comes if the server was down then: the most recommended candidate with enough recommends, else the next question of the stock, else (the
 * stock used up) the vote of a year ago. A picked candidate's member and its recommenders get their points in the
 * same transaction; the day is unique, so two servers cannot hang or pay twice.
 */
@Component
public class DailyVotePicker {

    /** How long a candidate that was taken down stays, for the limit of one a week. */
    static final Duration REMOVED_KEPT = Duration.ofDays(7);
    /** How long a candidate waits to be recommended enough: for so many votes, and at least so many days. */
    private static final int WAITING_VOTES = 10;
    static final int WAITING_LEAST_DAYS = 30;
    /** Candidates tried when the best ones change while they are being picked. */
    private static final int TRIES = 5;

    private final DailyVoteSettings settings;
    private final DailyVoteRepository votes;
    private final DailyVoteCandidateRepository candidates;
    private final DailyVoteMarkRepository marks;
    private final DailyVoteBallotRepository ballots;
    private final DailyVoteQuestions questions;
    private final DailyVotePoints points;
    private final DailyVotePhotos photos;
    private final StorageTimeZone storageTimeZone;
    private final TransactionTemplate transactions;
    private final SiteRestrictions restrictions;

    public DailyVotePicker(DailyVoteSettings settings, DailyVoteRepository votes, DailyVoteCandidateRepository candidates,
                           DailyVoteMarkRepository marks, DailyVoteBallotRepository ballots, DailyVoteQuestions questions,
                           DailyVotePoints points, DailyVotePhotos photos, StorageTimeZone storageTimeZone, TransactionTemplate transactions,
                           SiteRestrictions restrictions) {
        this.restrictions = restrictions;
        this.settings = settings;
        this.votes = votes;
        this.candidates = candidates;
        this.marks = marks;
        this.ballots = ballots;
        this.questions = questions;
        this.points = points;
        this.photos = photos;
        this.storageTimeZone = storageTimeZone;
        this.transactions = transactions;
    }

    LocalDate today() {
        return LocalDate.now(storageTimeZone.zone());
    }

    Instant startOfToday() {
        return startOf(today());
    }

    private Instant startOf(LocalDate day) {
        return day.atStartOfDay(storageTimeZone.zone()).toInstant();
    }

    /** The candidate that is hung now; empty when it came from the stock. */
    Optional<Long> hungCandidate() {
        return running().map(DailyVote::getCandidateId);
    }

    boolean isHung(Long candidateId) {
        return hungCandidate().filter(candidateId::equals).isPresent();
    }

    /** How many days a candidate waits before it is missed. */
    int waitingDays() {
        return Math.max(WAITING_LEAST_DAYS, WAITING_VOTES * settings.days());
    }

    /** The vote whose days are not over by the setting of now, nor were at a {@link #purge}; empty until the next one is hung. */
    Optional<DailyVote> running() {
        var day = today();
        return votes.findFirstByVoteDateLessThanEqualOrderByVoteDateDesc(day)
                .filter(vote -> !vote.isEnded() && !lastDay(vote).isBefore(day));
    }

    LocalDate lastDay(DailyVote vote) {
        return vote.getVoteDate().plusDays(settings.days() - 1L);
    }

    /** The vote of now, hung when the last one is over. Call it outside a transaction. */
    public DailyVote current() {
        var day = today();
        return running().orElseGet(() -> {
            try {
                return transactions.execute(status -> hang(day));
            } catch (DataIntegrityViolationException alreadyHung) {
                return votes.findByVoteDate(day).orElseThrow(() -> alreadyHung);
            }
        });
    }

    private DailyVote hang(LocalDate day) {
        // Read-only: a member's candidate would be paid points and get no votes, so it waits.
        if (restrictions.readOnly()) {
            return hangFromStock(day);
        }
        for (var id : candidates.best(Status.WAITING, settings.minRecommends(), Limit.of(TRIES))) {
            var candidate = candidates.findLocked(id).filter(found -> found.isWaiting() && !found.isHidden()).orElse(null);
            if (candidate != null) {
                candidate.close(Status.PICKED);
                var vote = votes.saveAndFlush(DailyVote.of(day, candidate));
                points.picked(day, candidate.getAuthorId(), photos.byAuthor(id), marks.usersOf(id, Kind.RECOMMEND));
                return vote;
            }
        }
        return hangFromStock(day);
    }

    private DailyVote hangFromStock(LocalDate day) {
        var question = questions.take(day);
        if (question.isEmpty()) {
            var yearAgo = votes.findFirstByHiddenFalseAndVoteDateLessThanEqualOrderByVoteDateDesc(day.minusYears(1));
            if (yearAgo.isPresent()) {
                return votes.saveAndFlush(DailyVote.ofStock(day, yearAgo.get().getChoiceA(), yearAgo.get().getChoiceB()));
            }
        }
        var next = question.orElseGet(() -> questions.takeAgain(day));
        var vote = votes.saveAndFlush(DailyVote.ofStock(day, next.getChoiceA(), next.getChoiceB()));
        photos.copyToVote(next.getId(), vote.getId());
        return vote;
    }

    /**
     * Removes the vote that came from this candidate, which was taken down. In the place of the vote of now comes a question
     * of the stock for the rest of its days: whoever voted may vote again, without points a second time.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    void remove(Long candidateId) {
        boolean hung = isHung(candidateId);
        votes.findByCandidateId(candidateId).ifPresent(vote -> {
            ballots.deleteOf(vote.getId());
            votes.delete(vote);
            votes.flush();
            if (hung) {
                hangFromStock(vote.getVoteDate());
            }
        });
    }

    @JobLabel("A vs B 걸기")
    @Scheduled(cron = "${javaboard.daily-vote.cron:1 0 0 * * *}", zone = "${" + StorageTimeZone.PROPERTY + ":Asia/Seoul}")
    public void nightly() {
        purge();
        if (settings.enabled()) {
            current();
        }
    }

    /** Deletes who chose what in votes that are over, their photos, and candidates no longer needed, and tells apart those that waited too long; also at startup, for a server that was down at midnight. */
    @EventListener(ApplicationReadyEvent.class)
    public void purge() {
        transactions.executeWithoutResult(status -> {
            // Nothing runs just after midnight, before the next one is hung: all are over then.
            var hung = running();
            var hungOn = hung.map(DailyVote::getVoteDate);
            var over = hungOn.orElse(today().plusDays(1));
            // Without the choices nobody could tell who voted: these do not run again when the days are made longer.
            votes.endBefore(over);
            ballots.deleteBefore(over);
            var now = Instant.now();
            // A picked one's recommends and reports are kept while it hangs: taken down then, its points go back.
            marks.deleteOfClosed(startOf(hungOn.orElse(today())));
            // A picked one stays as long as its vote is among the past ones shown, which name its member.
            var pickedKept = Duration.ofDays((DailyVoteQueryService.MORE_PAST + 1L) * settings.days());
            candidates.deleteOld(now.minus(REMOVED_KEPT), now.minus(pickedKept));
            candidates.miss(now.minus(Duration.ofDays(waitingDays())), now);
            marks.deleteOfMissed();
            photos.deleteOver(hung);
        });
    }
}
