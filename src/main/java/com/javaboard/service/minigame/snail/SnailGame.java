package com.javaboard.service.minigame.snail;

import com.javaboard.domain.point.PointEntryType;
import com.javaboard.domain.point.PointReason;
import com.javaboard.dto.minigame.SnailPage;
import com.javaboard.dto.minigame.SnailResult;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.minigame.MiniGame;
import com.javaboard.service.minigame.MiniGamePlays;
import com.javaboard.service.point.PointChange;
import com.javaboard.service.point.PointLedger;
import com.javaboard.service.point.PointSettings;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The snail race: a member bets points on one snail, the server draws the finishing order ({@link SnailRace}) and pays
 * the bet snail's place, all in one transaction with one request; the page only shows the race. The bet is a
 * {@link PointReason#MINIGAME} charge the member must be able to pay, the payout a second entry of the same reason
 * (none when the snail paid nothing). A member plays at most {@link SnailSettings#dailyPlays()} rounds a day.
 */
@Service
public class SnailGame implements MiniGame {

    public static final String KEY = "snail";
    public static final String NAME = "달팽이 경주";
    public static final String OFF = "달팽이 경주를 쓰지 않습니다.";
    public static final String POINTS_OFF = "포인트 설정이 되지 않아서 게임을 할 수 없습니다. 관리자에게 포인트 설정을 요청하세요";

    private final SnailSettings settings;
    private final SnailRace race;
    private final MiniGamePlays plays;
    private final PointLedger ledger;
    private final PointSettings pointSettings;

    public SnailGame(SnailSettings settings, SnailRace race, MiniGamePlays plays, PointLedger ledger,
                     PointSettings pointSettings) {
        this.settings = settings;
        this.race = race;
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
        return "달팽이 한 마리에 포인트를 걸고 경주를 지켜봐요.";
    }

    @Override
    public String path() {
        return "/games/snail";
    }

    @Override
    public String icon() {
        return "games/snail :: icon";
    }

    @Override
    public boolean enabled() {
        return settings.enabled();
    }

    /** The page's rules, and the rounds left today for a signed-in member ({@code userId} null for visitors). */
    @Transactional(readOnly = true)
    public SnailPage page(Long userId) {
        int daily = settings.dailyPlays();
        return new SnailPage(settings.snails(), settings.minBet(), settings.maxBet(), settings.firstTimes(),
                settings.secondTimes(), settings.thirdTimes(), daily, pointSettings.enabled(),
                userId == null ? null : plays.left(userId, KEY, daily));
    }

    /**
     * Runs one race with the member's bet. 404 when the game is off; 409 while points are off or after today's last
     * round; 400 for a snail or bet out of range; 403 when the member cannot pay the bet.
     */
    @Transactional
    public SnailResult play(Long userId, Integer snail, Long bet) {
        if (!settings.enabled()) {
            throw new BusinessException(HttpStatus.NOT_FOUND, OFF);
        }
        if (!pointSettings.enabled()) {
            throw new BusinessException(HttpStatus.CONFLICT, POINTS_OFF);
        }
        int snails = settings.snails();
        if (snail == null || snail < 1 || snail > snails) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "snail", "달팽이를 고르세요.");
        }
        if (bet == null || bet < settings.minBet() || bet > settings.maxBet()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "bet",
                    "포인트는 " + settings.minBet() + "~" + settings.maxBet() + "점 사이로 거세요.");
        }
        int daily = settings.dailyPlays();
        int round = plays.take(userId, KEY, daily);
        String refId = KEY + ":" + plays.today() + ":" + round;
        var charged = ledger.apply(new PointChange(userId, PointEntryType.USE, -bet, PointReason.MINIGAME, refId, null,
                NAME + " " + snail + "번에 걸기", false, true)).orElseThrow();
        var order = race.run(snails);
        int place = order.indexOf(snail) + 1;
        long payout = race.payout(place, bet);
        long balance = charged.getBalanceAfter();
        if (payout > 0) {
            balance = ledger.apply(new PointChange(userId, PointEntryType.EARN, payout, PointReason.MINIGAME, refId, null,
                    NAME + " " + place + "등", false, false)).orElseThrow().getBalanceAfter();
        }
        plays.score(userId, KEY, plays.today(), payout - bet);
        return new SnailResult(snail, bet, order, place, payout, balance, daily - round);
    }
}
