package com.javaboard.service.minigame.sutda;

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
 * The settings of 섯다 (admin menu 미니 게임): on/off (off by default), the smallest and largest bet, what a win pays
 * (times everything put in, one decimal place) and how many rounds a member may play a day.
 */
@Component
public class SutdaSettings implements MiniGameSettings {

    public static final String ENABLED_KEY = "minigame.sutda.enabled";
    public static final String MIN_BET_KEY = "minigame.sutda.min_bet";
    public static final String MAX_BET_KEY = "minigame.sutda.max_bet";
    public static final String WIN_TIMES_KEY = "minigame.sutda.win_times";
    public static final String DAILY_PLAYS_KEY = "minigame.sutda.daily_plays";

    /**
     * The most a win may pay without a member who folds their bad hands gaining points in the long run: at 1.8 they get
     * back 95 of 100 on average, at 1.9 already 104 (counted over every deal in SutdaHandTest).
     */
    public static final String DEFAULT_TIMES = "1.8";
    public static final int MAX_BET = 1_000_000;
    public static final int MAX_TIMES = 10;
    public static final int MAX_PLAYS = 1000;

    private static final SiteSettingDefinition ENABLED =
            SiteSettingDefinition.bool(ENABLED_KEY, false, "섯다 사용 (포인트가 켜져 있어야 함)");
    private static final NumberSetting MIN_BET = new NumberSetting(MIN_BET_KEY, 200, 1, MAX_BET);
    private static final NumberSetting MAX_BET_SETTING = new NumberSetting(MAX_BET_KEY, 1000, 1, MAX_BET);
    private static final DecimalSetting WIN_TIMES = new DecimalSetting(WIN_TIMES_KEY, DEFAULT_TIMES, 1, MAX_TIMES);
    private static final NumberSetting DAILY_PLAYS = new NumberSetting(DAILY_PLAYS_KEY, 20, 1, MAX_PLAYS);

    private final CachedSetting<Boolean> enabled;
    private final CachedSetting<Integer> minBet;
    private final CachedSetting<Integer> maxBet;
    private final CachedSetting<BigDecimal> winTimes;
    private final CachedSetting<Integer> dailyPlays;

    public SutdaSettings(SettingCache cache) {
        this.enabled = cache.flag(ENABLED);
        this.minBet = cache.number(MIN_BET);
        this.maxBet = cache.number(MAX_BET_SETTING);
        this.winTimes = cache.decimal(WIN_TIMES);
        this.dailyPlays = cache.number(DAILY_PLAYS);
    }

    @Override
    public String gameKey() {
        return SutdaGame.KEY;
    }

    @Override
    public String gameLabel() {
        return SutdaGame.NAME;
    }

    @Override
    public String gameDescription() {
        return "회원이 포인트를 걸고 화투 두 장으로 컴퓨터와 겨룹니다. 패는 서버가 돌립니다. 앱에는 나오지 않습니다. 포인트가 켜져 있어야 합니다.";
    }

    @Override
    public String gamePage() {
        return "/games/sutda";
    }

    @Override
    public int gameOrder() {
        return 15;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(
                ENABLED,
                MIN_BET.definition("섯다 최소 베팅 포인트", invalidPoints()),
                MAX_BET_SETTING.definition("섯다 최대 베팅 포인트 (가기를 고르면 같은 포인트를 한 번 더 걺)", invalidPoints()),
                WIN_TIMES.definition("섯다 이겼을 때 배수 (건 포인트 모두 × 배수를 돌려줌. 1.8이면 100점에 평균 95점쯤, 1.9부터는 할수록 포인트가 늘 수 있음)",
                        "배수는 1~" + MAX_TIMES + " 사이의 숫자여야 합니다(소수 첫째 자리까지, 예: 1.8)."),
                DAILY_PLAYS.definition("섯다 하루 판 수 (회원마다)",
                        "하루 판 수는 1~" + MAX_PLAYS + " 사이의 정수여야 합니다."));
    }

    private static String invalidPoints() {
        return "포인트는 범위 안의 정수여야 합니다(최대 " + MAX_BET + ").";
    }

    public boolean enabled() {
        return enabled.get();
    }

    public int minBet() {
        return Math.min(minBet.get(), maxBet.get());
    }

    public int maxBet() {
        return Math.max(minBet.get(), maxBet.get());
    }

    public BigDecimal winTimes() {
        return winTimes.get();
    }

    public int dailyPlays() {
        return dailyPlays.get();
    }
}
