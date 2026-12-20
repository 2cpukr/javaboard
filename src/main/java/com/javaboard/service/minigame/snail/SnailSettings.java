package com.javaboard.service.minigame.snail;

import com.javaboard.service.minigame.MiniGameSettings;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.NumberSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SiteSettingDefinition;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;

/**
 * The snail race's settings (admin menu 미니 게임; group 출석·미니 게임 on the site settings screen): on/off (off by
 * default), how many snails run, the smallest and largest bet, what the first and second snail pay (times the bet), the
 * third's consolation points and how many rounds a member may play a day.
 */
@Component
public class SnailSettings implements MiniGameSettings {

    public static final String ENABLED_KEY = "minigame.snail.enabled";
    public static final String SNAILS_KEY = "minigame.snail.snails";
    public static final String MIN_BET_KEY = "minigame.snail.min_bet";
    public static final String MAX_BET_KEY = "minigame.snail.max_bet";
    public static final String FIRST_TIMES_KEY = "minigame.snail.first_times";
    public static final String SECOND_TIMES_KEY = "minigame.snail.second_times";
    public static final String THIRD_POINTS_KEY = "minigame.snail.third_points";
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
    private static final NumberSetting FIRST_TIMES = new NumberSetting(FIRST_TIMES_KEY, 3, 1, MAX_TIMES);
    private static final NumberSetting SECOND_TIMES = new NumberSetting(SECOND_TIMES_KEY, 1, 0, MAX_TIMES);
    private static final NumberSetting THIRD_POINTS = new NumberSetting(THIRD_POINTS_KEY, 50, 0, MAX_BET);
    private static final NumberSetting DAILY_PLAYS = new NumberSetting(DAILY_PLAYS_KEY, 20, 1, MAX_PLAYS);

    private final CachedSetting<Boolean> enabled;
    private final CachedSetting<Integer> snails;
    private final CachedSetting<Integer> minBet;
    private final CachedSetting<Integer> maxBet;
    private final CachedSetting<Integer> firstTimes;
    private final CachedSetting<Integer> secondTimes;
    private final CachedSetting<Integer> thirdPoints;
    private final CachedSetting<Integer> dailyPlays;

    public SnailSettings(SettingCache cache, @Value("${javaboard.minigame.cache-ttl:30s}") Duration ttl) {
        this.enabled = cache.flag(ENABLED, ttl);
        this.snails = cache.number(SNAILS, ttl);
        this.minBet = cache.number(MIN_BET, ttl);
        this.maxBet = cache.number(MAX_BET_SETTING, ttl);
        this.firstTimes = cache.number(FIRST_TIMES, ttl);
        this.secondTimes = cache.number(SECOND_TIMES, ttl);
        this.thirdPoints = cache.number(THIRD_POINTS, ttl);
        this.dailyPlays = cache.number(DAILY_PLAYS, ttl);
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
                SNAILS.definition("달팽이 경주 달팽이 수",
                        "달팽이 수는 " + MIN_SNAILS + "~" + MAX_SNAILS + "마리여야 합니다."),
                MIN_BET.definition("달팽이 경주 최소 베팅 포인트", invalidPoints()),
                MAX_BET_SETTING.definition("달팽이 경주 최대 베팅 포인트", invalidPoints()),
                FIRST_TIMES.definition("달팽이 경주 1등 배수 (베팅 포인트 × 배수를 돌려줌)",
                        "배수는 1~" + MAX_TIMES + " 사이의 정수여야 합니다."),
                SECOND_TIMES.definition("달팽이 경주 2등 배수 (1이면 본전, 0이면 없음)",
                        "배수는 0~" + MAX_TIMES + " 사이의 정수여야 합니다."),
                THIRD_POINTS.definition("달팽이 경주 3등 위로 포인트 (0이면 없음)", invalidPoints()),
                DAILY_PLAYS.definition("달팽이 경주 하루 판 수 (회원마다)",
                        "하루 판 수는 1~" + MAX_PLAYS + " 사이의 정수여야 합니다."));
    }

    private static String invalidPoints() {
        return "포인트는 범위 안의 정수여야 합니다(최대 " + MAX_BET + ").";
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

    public int firstTimes() {
        return firstTimes.get();
    }

    public int secondTimes() {
        return secondTimes.get();
    }

    public int thirdPoints() {
        return thirdPoints.get();
    }

    public int dailyPlays() {
        return dailyPlays.get();
    }
}
