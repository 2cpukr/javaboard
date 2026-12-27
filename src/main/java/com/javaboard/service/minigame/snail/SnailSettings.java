package com.javaboard.service.minigame.snail;

import com.javaboard.service.minigame.MiniGameSettings;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.DecimalSetting;
import com.javaboard.service.settings.NumberSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SiteSettingDefinition;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;

/**
 * The snail race's settings (admin menu 미니 게임; group 미니 게임 on the site settings screen): on/off (off by
 * default), how many snails run, the smallest and largest bet, what the first three snails pay (times the bet, one
 * decimal place) and how many rounds a member may play a day.
 */
@Component
public class SnailSettings implements MiniGameSettings {

    public static final String ENABLED_KEY = "minigame.snail.enabled";
    public static final String SNAILS_KEY = "minigame.snail.snails";
    public static final String MIN_BET_KEY = "minigame.snail.min_bet";
    public static final String MAX_BET_KEY = "minigame.snail.max_bet";
    public static final String FIRST_TIMES_KEY = "minigame.snail.first_times";
    public static final String SECOND_TIMES_KEY = "minigame.snail.second_times";
    public static final String THIRD_TIMES_KEY = "minigame.snail.third_times";
    public static final String DAILY_PLAYS_KEY = "minigame.snail.daily_plays";

    public static final int MIN_SNAILS = 3;
    public static final int MAX_SNAILS = 8;
    public static final int MAX_BET = 1_000_000;
    public static final int MAX_TIMES = 100;
    public static final int MAX_PLAYS = 1000;

    private static final SiteSettingDefinition ENABLED =
            SiteSettingDefinition.bool(ENABLED_KEY, false, "달팽이 경주 사용 (포인트가 켜져 있어야 함)");
    private static final NumberSetting SNAILS = new NumberSetting(SNAILS_KEY, 5, MIN_SNAILS, MAX_SNAILS);
    private static final NumberSetting MIN_BET = new NumberSetting(MIN_BET_KEY, 200, 1, MAX_BET);
    private static final NumberSetting MAX_BET_SETTING = new NumberSetting(MAX_BET_KEY, 1000, 1, MAX_BET);
    private static final DecimalSetting FIRST_TIMES = new DecimalSetting(FIRST_TIMES_KEY, "2.5", 1, MAX_TIMES);
    private static final DecimalSetting SECOND_TIMES = new DecimalSetting(SECOND_TIMES_KEY, "1.5", 0, MAX_TIMES);
    private static final DecimalSetting THIRD_TIMES = new DecimalSetting(THIRD_TIMES_KEY, "0.5", 0, MAX_TIMES);
    private static final NumberSetting DAILY_PLAYS = new NumberSetting(DAILY_PLAYS_KEY, 20, 1, MAX_PLAYS);

    private final CachedSetting<Boolean> enabled;
    private final CachedSetting<Integer> snails;
    private final CachedSetting<Integer> minBet;
    private final CachedSetting<Integer> maxBet;
    private final CachedSetting<BigDecimal> firstTimes;
    private final CachedSetting<BigDecimal> secondTimes;
    private final CachedSetting<BigDecimal> thirdTimes;
    private final CachedSetting<Integer> dailyPlays;

    public SnailSettings(SettingCache cache) {
        this.enabled = cache.flag(ENABLED);
        this.snails = cache.number(SNAILS);
        this.minBet = cache.number(MIN_BET);
        this.maxBet = cache.number(MAX_BET_SETTING);
        this.firstTimes = cache.decimal(FIRST_TIMES);
        this.secondTimes = cache.decimal(SECOND_TIMES);
        this.thirdTimes = cache.decimal(THIRD_TIMES);
        this.dailyPlays = cache.number(DAILY_PLAYS);
    }

    @Override
    public String gameKey() {
        return SnailGame.KEY;
    }

    @Override
    public String gameLabel() {
        return "달팽이 경주";
    }

    @Override
    public String gameDescription() {
        return "회원이 포인트를 걸고 달팽이를 고르면 서버가 순위를 정합니다. 포인트가 켜져 있어야 합니다.";
    }

    @Override
    public String gamePage() {
        return "/games/snail";
    }

    @Override
    public int gameOrder() {
        return 10;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(
                ENABLED,
                SNAILS.definition("달팽이 경주 달팽이 수 (" + MIN_SNAILS + "~" + MAX_SNAILS + "마리)",
                        "달팽이 수는 " + MIN_SNAILS + "~" + MAX_SNAILS + "마리여야 합니다."),
                MIN_BET.definition("달팽이 경주 최소 베팅 포인트", invalidPoints()),
                MAX_BET_SETTING.definition("달팽이 경주 최대 베팅 포인트", invalidPoints()),
                FIRST_TIMES.definition("달팽이 경주 1등 배수 (베팅 포인트 × 배수를 돌려줌)",
                        invalidTimes(1)),
                SECOND_TIMES.definition("달팽이 경주 2등 배수 (1이면 본전, 0이면 없음)",
                        invalidTimes(0)),
                THIRD_TIMES.definition("달팽이 경주 3등 배수 (0이면 없음)", invalidTimes(0)),
                DAILY_PLAYS.definition("달팽이 경주 하루 판 수 (회원마다)",
                        "하루 판 수는 1~" + MAX_PLAYS + " 사이의 정수여야 합니다."));
    }

    private static String invalidPoints() {
        return "포인트는 범위 안의 정수여야 합니다(최대 " + MAX_BET + ").";
    }

    private static String invalidTimes(int min) {
        return "배수는 " + min + "~" + MAX_TIMES + " 사이의 숫자여야 합니다(소수 첫째 자리까지, 예: 1.5).";
    }

    /** Every snail is as likely to win ({@link SnailRace}), so each paying place comes up once in as many rounds as snails. */
    @Override
    public Payback payback() {
        return new Payback(SNAILS_KEY, List.of(FIRST_TIMES_KEY, SECOND_TIMES_KEY, THIRD_TIMES_KEY));
    }

    public boolean enabled() {
        return enabled.get();
    }

    public int snails() {
        return snails.get();
    }

    public int minBet() {
        return Math.min(minBet.get(), maxBet.get());
    }

    public int maxBet() {
        return Math.max(minBet.get(), maxBet.get());
    }

    public BigDecimal firstTimes() {
        return firstTimes.get();
    }

    public BigDecimal secondTimes() {
        return secondTimes.get();
    }

    public BigDecimal thirdTimes() {
        return thirdTimes.get();
    }

    public int dailyPlays() {
        return dailyPlays.get();
    }
}
