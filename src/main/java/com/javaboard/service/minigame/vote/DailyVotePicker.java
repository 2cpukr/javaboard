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
 * Hangs one vote a day (storage time zone), by itself just after midnight, or when the first reader comes if the server
 * was down then: the most recommended candidate with enough recommends, else the next question of the stock, else (the
 * stock used up) the vote of a year ago. A picked candidate's member and its first recommenders get their points in the
 * same transaction; the day is unique, so two servers cannot hang or pay twice.
 */
@Component
public class DailyVotePicker {

    /** How long a candidate that was taken down stays, for the limit of one a week. */
    static final Duration REMOVED_KEPT = Duration.ofDays(7);
    /** How long a picked one stays: as long as its vote is among the past ones shown, which name its member. */
    static final Duration PICKED_KEPT = Duration.ofDays(DailyVoteQueryService.MORE_PAST + 1);
    /** How long a candidate waits to be recommended enough. */
    static final Duration WAITING_KEPT = Duration.ofDays(30);
    /** Candidates tried when the best ones change while they are being picked. */
    private static final int TRIES = 5;

    private final DailyVoteSettings settings;
    private final DailyVoteRepository votes;
    private final DailyVoteCandidateRepository candidates;
    private final DailyVoteMarkRepository marks;
    private final DailyVoteBallotRepository ballots;
    private final DailyVoteStock stock;
    private final DailyVotePoints points;
    private final StorageTimeZone storageTimeZone;
    private final TransactionTemplate transactions;

    public DailyVotePicker(DailyVoteSettings settings, DailyVoteRepository votes, DailyVoteCandidateRepository candidates,
                           DailyVoteMarkRepository marks, DailyVoteBallotRepository ballots, DailyVoteStock stock,
                           DailyVotePoints points, StorageTimeZone storageTimeZone, TransactionTemplate transactions) {
        this.settings = settings;
        this.votes = votes;
        this.candidates = candidates;
        this.marks = marks;
        this.ballots = ballots;
        this.stock = stock;
        this.points = points;
        this.storageTimeZone = storageTimeZone;
        this.transactions = transactions;
    }

    LocalDate today() {
        return LocalDate.now(storageTimeZone.zone());
    }

    Instant startOfToday() {
        return today().atStartOfDay(storageTimeZone.zone()).toInstant();
    }

    /** The candidate that is today's vote; empty when it came from the stock. */
    Optional<Long> todaysCandidate() {
        return votes.findByVoteDate(today()).map(DailyVote::getCandidateId);
    }

    boolean isToday(Long candidateId) {
        return todaysCandidate().filter(candidateId::equals).isPresent();
    }

    /** Today's vote, hung now when it is not yet. Call it outside a transaction. */
    public DailyVote current() {
        var day = today();
        return votes.findByVoteDate(day).orElseGet(() -> {
            try {
                return transactions.execute(status -> hang(day));
            } catch (DataIntegrityViolationException alreadyHung) {
                return votes.findByVoteDate(day).orElseThrow(() -> alreadyHung);
            }
        });
    }

    private DailyVote hang(LocalDate day) {
        for (var id : candidates.best(Status.WAITING, settings.minRecommends(), Limit.of(TRIES))) {
            var candidate = candidates.findLocked(id).filter(DailyVoteCandidate::isWaiting).orElse(null);
            if (candidate != null) {
                candidate.close(Status.PICKED);
                var vote = votes.saveAndFlush(DailyVote.of(day, candidate));
                points.picked(day, candidate.getAuthorId(),
                        marks.usersOf(id, Kind.RECOMMEND, Limit.of(Math.max(1, settings.recommenders()))));
                return vote;
            }
        }
        return votes.saveAndFlush(fromStock(day));
    }

    private DailyVote fromStock(LocalDate day) {
        int number = votes.lastStockNo().orElse(0) + 1;
        if (number > stock.size()) {
            Optional<DailyVote> yearAgo = votes.findByVoteDate(day.minusYears(1));
            if (yearAgo.isPresent()) {
                return DailyVote.ofStock(day, yearAgo.get().getChoiceA(), yearAgo.get().getChoiceB(), null);
            }
        }
        var question = stock.at(number);
        return DailyVote.ofStock(day, question.a(), question.b(), number);
    }

    /**
     * Puts a question of the stock in the place of today's vote when it came from this candidate (taken down after
     * reports). What was voted so far goes; whoever voted may vote again, without points a second time.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    void replaceToday(Long candidateId) {
        var day = today();
        votes.findByVoteDate(day).filter(vote -> candidateId.equals(vote.getCandidateId())).ifPresent(vote -> {
            ballots.deleteOf(vote.getId());
            votes.delete(vote);
            votes.flush();
            votes.saveAndFlush(fromStock(day));
        });
    }

    @JobLabel("오늘의 한 표 걸기")
    @Scheduled(cron = "${javaboard.daily-vote.cron:1 0 0 * * *}", zone = "${" + StorageTimeZone.PROPERTY + ":Asia/Seoul}")
    public void nightly() {
        purge();
        if (settings.enabled()) {
            current();
        }
    }

    /** Deletes who chose what on past days, and candidates no longer needed; also at startup, for a server that was down at midnight. */
    @EventListener(ApplicationReadyEvent.class)
    public void purge() {
        transactions.executeWithoutResult(status -> {
            ballots.deleteBefore(today());
            var now = Instant.now();
            // A picked one's recommends and reports are kept for its day: taken down then, its points go back.
            marks.deleteOfClosed(startOfToday());
            candidates.deleteOld(now.minus(REMOVED_KEPT), now.minus(PICKED_KEPT), now.minus(WAITING_KEPT));
        });
    }
}
