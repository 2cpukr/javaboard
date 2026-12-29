package com.javaboard.service.minigame.sutda;

import com.javaboard.config.StorageTimeZone;
import com.javaboard.domain.minigame.SutdaRound;
import com.javaboard.domain.point.PointEntryType;
import com.javaboard.domain.point.PointHistory;
import com.javaboard.domain.point.PointReason;
import com.javaboard.dto.minigame.SutdaCard;
import com.javaboard.dto.minigame.SutdaHand;
import com.javaboard.dto.minigame.SutdaPage;
import com.javaboard.dto.minigame.SutdaResult;
import com.javaboard.dto.minigame.SutdaResult.Outcome;
import com.javaboard.exception.BusinessException;
import com.javaboard.repository.minigame.SutdaRoundRepository;
import com.javaboard.service.minigame.MiniGame;
import com.javaboard.service.minigame.MiniGamePlays;
import com.javaboard.service.point.PointChange;
import com.javaboard.service.point.PointLedger;
import com.javaboard.service.point.PointSettings;
import com.javaboard.service.system.JobLabel;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 섯다 against the computer. {@link #deal} takes the bet and deals both hands on the server ({@link SutdaDeck}); the
 * member sees their own and either goes ({@link #go}: the same points again, the better hand wins) or folds
 * ({@link #fold}: the bet is lost). The round waits in {@code sutda_rounds} meanwhile, so closing the page changes
 * nothing. Points are {@link PointReason#MINIGAME}, target "sutda:date:round". On the web only (user decision
 * 2026-12-28).
 */
@Service
public class SutdaGame implements MiniGame {

    public static final String KEY = "sutda";
    public static final String NAME = "섯다";
    public static final String OFF = "섯다를 쓰지 않습니다.";
    public static final String POINTS_OFF = "포인트 설정이 되지 않아서 게임을 할 수 없습니다. 관리자에게 포인트 설정을 요청하세요";
    static final String UNFINISHED = "받은 패로 먼저 가기나 죽기를 고르세요.";
    static final String FINISHED = "이미 끝난 판입니다.";
    static final String TWICE = "가기까지 하려면 걸 포인트의 두 배가 있어야 합니다.";

    private final SutdaSettings settings;
    private final SutdaDeck deck;
    private final SutdaRoundRepository rounds;
    private final MiniGamePlays plays;
    private final PointLedger ledger;
    private final PointSettings pointSettings;

    public SutdaGame(SutdaSettings settings, SutdaDeck deck, SutdaRoundRepository rounds, MiniGamePlays plays,
                     PointLedger ledger, PointSettings pointSettings) {
        this.settings = settings;
        this.deck = deck;
        this.rounds = rounds;
        this.plays = plays;
        this.ledger = ledger;
        this.pointSettings = pointSettings;
    }

    @Override
    public String key() {
        return KEY;
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public String summary() {
        return "화투 두 장으로 컴퓨터와 족보를 겨뤄요.";
    }

    @Override
    public String path() {
        return "/games/sutda";
    }

    @Override
    public String icon() {
        return "games/sutda :: icon";
    }

    @Override
    public boolean enabled() {
        return settings.enabled();
    }

    @Override
    public boolean inApp() {
        return false;
    }

    @Override
    public int order() {
        return 10;
    }

    /** The page's rules, and for a signed-in member ({@code userId} null for visitors) the rounds left today and the hand they hold. */
    @Transactional(readOnly = true)
    public SutdaPage page(Long userId) {
        int daily = settings.dailyPlays();
        var round = userId == null ? null : rounds.findById(userId).orElse(null);
        return new SutdaPage(settings.minBet(), settings.maxBet(), settings.winTimes(), daily, pointSettings.enabled(),
                userId == null ? null : plays.left(userId, KEY, daily),
                round == null ? null : round.key(), round == null ? 0 : round.getBet(),
                round == null ? null : hand(round, 0));
    }

    /**
     * Takes the bet and deals the cards. 404 when the game is off; 409 while points are off, with a round unfinished
     * or after today's last one; 400 for a bet out of range; 403 when the member could not pay it twice.
     */
    @Transactional
    public void deal(Long userId, Long bet) {
        requireOpen();
        if (bet == null || bet < settings.minBet() || bet > settings.maxBet()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "bet",
                    "포인트는 " + settings.minBet() + "~" + settings.maxBet() + "점 사이로 거세요.");
        }
        // The day's row is locked first, so two requests at once cannot both find no round.
        int round = plays.take(userId, KEY, settings.dailyPlays());
        if (rounds.existsById(userId)) {
            throw new BusinessException(HttpStatus.CONFLICT, UNFINISHED);
        }
        var dealt = new SutdaRound(userId, plays.today(), round, bet, deck.deal());
        if (move(dealt, -bet, "걸기").getBalanceAfter() < bet) {
            throw new BusinessException(HttpStatus.FORBIDDEN, TWICE);
        }
        rounds.save(dealt);
    }

    /**
     * Puts the same points in again and compares the hands: the winner gets everything put in × {@code win_times}, a
     * draw gives it back. 403, the round still waiting, when the member can no longer pay. {@code key} is the round the
     * member saw ({@link SutdaPage#round}).
     */
    @Transactional
    public SutdaResult go(Long userId, String key) {
        var round = finish(userId, key);
        move(round, -round.getBet(), "가기");
        var mine = hand(round, 0);
        var computers = hand(round, 2);
        long all = round.getBet() * 2;
        int better = Integer.compare(mine.strength(), computers.strength());
        long payout = better < 0 ? 0
                : better == 0 ? all : settings.winTimes().multiply(BigDecimal.valueOf(all)).longValue();
        if (payout > 0) {
            move(round, payout, better == 0 ? "비김" : "이김");
        }
        var outcome = better > 0 ? Outcome.WON : better == 0 ? Outcome.DREW : Outcome.LOST;
        return new SutdaResult(mine, computers, outcome, all, payout, round.getBet());
    }

    /** Gives the round up; the bet was taken when the cards were dealt. */
    @Transactional
    public SutdaResult fold(Long userId, String key) {
        var round = finish(userId, key);
        return new SutdaResult(hand(round, 0), hand(round, 2), Outcome.FOLDED, round.getBet(), 0, round.getBet());
    }

    @JobLabel("섯다의 고르지 않은 지난 판 지우기")
    @Scheduled(cron = "${javaboard.minigame.purge-cron:0 9 0 * * *}", zone = "${" + StorageTimeZone.PROPERTY + ":Asia/Seoul}")
    @Transactional
    public void purge() {
        // Yesterday's stay a day longer: cards dealt just before midnight are not lost.
        purgeBefore(plays.today().minusDays(1));
    }

    /** Deletes the rounds dealt before {@code day} and never answered, as folded; returns how many. */
    @Transactional
    public int purgeBefore(LocalDate day) {
        return rounds.deleteBefore(day);
    }

    /**
     * The member's waiting round, no longer waiting. 409 when it is not the one they saw: over already (a button pressed
     * twice), also when they were dealt the next one in another tab.
     */
    private SutdaRound finish(Long userId, String key) {
        requireOpen();
        var round = rounds.findLocked(userId).filter(waiting -> waiting.key().equals(key))
                .orElseThrow(() -> new BusinessException(HttpStatus.CONFLICT, FINISHED));
        rounds.delete(round);
        return round;
    }

    private void requireOpen() {
        if (!settings.enabled()) {
            throw new BusinessException(HttpStatus.NOT_FOUND, OFF);
        }
        if (!pointSettings.enabled()) {
            throw new BusinessException(HttpStatus.CONFLICT, POINTS_OFF);
        }
    }

    /** Moves the points and counts them for the ranking of the day the cards were dealt. */
    private PointHistory move(SutdaRound round, long points, String what) {
        plays.score(round.getUserId(), KEY, round.getPlayDate(), points);
        return ledger.apply(new PointChange(round.getUserId(), points < 0 ? PointEntryType.USE : PointEntryType.EARN,
                points, PointReason.MINIGAME, KEY + ":" + round.key(), null,
                NAME + " " + what, false, points < 0)).orElseThrow();
    }

    private static SutdaHand hand(SutdaRound round, int from) {
        var cards = round.cardNumbers();
        return SutdaHand.of(new SutdaCard(cards.get(from)), new SutdaCard(cards.get(from + 1)));
    }
}
