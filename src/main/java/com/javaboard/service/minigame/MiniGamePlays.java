package com.javaboard.service.minigame;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.minigame.MiniGamePlay;
import com.javaboard.domain.minigame.MiniGamePlayId;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.minigame.MiniGamePlayRepository;
import com.javaboard.service.system.JobLabel;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;

/**
 * The daily limit of rounds of each game per member: a day (storage time zone) is one counted row per member and game.
 * The row also sums what the member won and lost that day ({@link #score}) for the ranking of today and last week
 * ({@link MiniGameRankings}); every night just after midnight the rows no ranking needs are deleted, so no longer history
 * of who played stays.
 */
@Component
public class MiniGamePlays {

    public static final String BUSY = "잠시 뒤에 다시 해 주세요.";

    private final MiniGamePlayRepository plays;
    private final StorageTimeZone storageTimeZone;

    public MiniGamePlays(MiniGamePlayRepository plays, StorageTimeZone storageTimeZone) {
        this.plays = plays;
        this.storageTimeZone = storageTimeZone;
    }

    /** Today in the storage time zone, which decides what "a day" is. */
    public LocalDate today() {
        return LocalDate.now(storageTimeZone.zone());
    }

    /** Rounds the member may still play of the game today. */
    @Transactional(readOnly = true)
    public int left(Long userId, String game, int limit) {
        return Math.max(0, limit - plays.findPlays(new MiniGamePlayId(userId, today(), game)).orElse(0));
    }

    /**
     * Counts one more round of the game today, in the caller's transaction (the row stays locked until it ends);
     * returns its number. 409 when the member already played {@code limit} rounds today.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public int take(Long userId, String game, int limit) {
        var id = new MiniGamePlayId(userId, today(), game);
        var row = plays.findLocked(id).orElse(null);
        if (row == null) {
            row = new MiniGamePlay(id);
            int round = row.play();
            plays.saveAndFlush(row);
            return round;
        }
        if (row.getPlays() >= limit) {
            throw new BusinessException(HttpStatus.CONFLICT, "오늘은 " + limit + "판을 모두 했습니다. 내일 다시 해 주세요.");
        }
        return row.play();
    }

    /**
     * Adds points won (above 0) or lost (below 0) in a round of the game on {@code day}, in the transaction that moves
     * them.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void score(Long userId, String game, LocalDate day, long points) {
        var id = new MiniGamePlayId(userId, day, game);
        plays.findLocked(id).orElseGet(() -> plays.save(new MiniGamePlay(id))).score(points);
    }

    /** The Monday of the week before {@code day}'s. */
    static LocalDate lastMonday(LocalDate day) {
        return day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(1);
    }

    @JobLabel("미니 게임 지난 판 수 지우기")
    @Scheduled(cron = "${javaboard.minigame.purge-cron:0 9 0 * * *}", zone = "${" + StorageTimeZone.PROPERTY + ":Asia/Seoul}")
    @Transactional
    public void purge() {
        purgeBefore(today());
    }

    /** Deletes the rows of days before {@code day}, those of a ranking only before the week before it; returns how many. */
    @Transactional
    public int purgeBefore(LocalDate day) {
        return plays.deleteBefore(day, lastMonday(day));
    }
}
