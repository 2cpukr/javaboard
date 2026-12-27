package com.javaboard.service.point.gift;

import com.javaboard.service.point.PointSettings;
import com.javaboard.service.settings.AppliedLimit;
import com.javaboard.service.settings.AppliedLimits;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.NumberSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Gifting points to another member ({@value #ENABLED_KEY}, off by default; works only while the point system is on):
 * the fee the giver pays on top (percent of the gift, gone from the site), how many gifts a member may send in a number of
 * days (e.g. 3 in 1 day or 1 in 3 days, counted back from now; 0 gifts = no limit), the smallest and largest gift, and the lowest member level that may give.
 */
@Component
public class PointGiftSettings implements SiteSettingDefinitions, AppliedLimits {

    public static final String ENABLED_KEY = "point.gift_enabled";
    public static final String FEE_KEY = "point.gift_fee_percent";
    public static final String DAYS_KEY = "point.gift_limit_days";
    public static final String COUNT_KEY = "point.gift_limit_count";
    public static final String MIN_KEY = "point.gift_min";
    public static final String MAX_KEY = "point.gift_max";
    public static final String LEVEL_KEY = "point.gift_min_level";
    static final int MAX_POINTS = 10_000_000;
    private static final SiteSettingDefinition ENABLED = SiteSettingDefinition.bool(ENABLED_KEY, false,
            "포인트 선물하기 사용 여부(포인트 시스템이 켜져 있을 때만)");

    private static final NumberSetting FEE = new NumberSetting(FEE_KEY, 10, 0, 100);
    private static final NumberSetting DAYS = new NumberSetting(DAYS_KEY, 3, 1, 365);
    private static final NumberSetting COUNT = new NumberSetting(COUNT_KEY, 1, 0, 1_000);
    private static final NumberSetting MIN = new NumberSetting(MIN_KEY, 1_000, 1, MAX_POINTS);
    private static final NumberSetting MAX = new NumberSetting(MAX_KEY, 50_000, 1, MAX_POINTS);
    private static final NumberSetting LEVEL = new NumberSetting(LEVEL_KEY, 2, 2, 100);

    private final PointSettings points;
    private final CachedSetting<Boolean> enabled;
    private final CachedSetting<Integer> fee;
    private final CachedSetting<Integer> days;
    private final CachedSetting<Integer> count;
    private final CachedSetting<Integer> min;
    private final CachedSetting<Integer> max;
    private final CachedSetting<Integer> level;

    public PointGiftSettings(SettingCache cache, PointSettings points) {
        this.points = points;
        this.enabled = cache.flag(ENABLED);
        this.fee = cache.number(FEE);
        this.days = cache.number(DAYS);
        this.count = cache.number(COUNT);
        this.min = cache.number(MIN);
        this.max = cache.number(MAX);
        this.level = cache.number(LEVEL);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.POINT;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(
                ENABLED,
                FEE.definition("포인트 선물 수수료(%, 보내는 사람이 선물에 더해 내고 사라짐)",
                        "포인트 선물 수수료는 0~100 사이의 정수여야 합니다."),
                DAYS.definition("포인트 선물 횟수를 세는 기간(일, 횟수는 point.gift_limit_count)",
                        "포인트 선물 기간은 1~365 사이의 정수여야 합니다."),
                COUNT.definition("선물 횟수를 세는 기간(point.gift_limit_days)에 회원 한 명이 보낼 수 있는 선물 수(0이면 제한 없음)",
                        "포인트 선물 횟수는 0~1000 사이의 정수여야 합니다."),
                MIN.definition("한 번에 선물할 수 있는 가장 적은 포인트",
                        "포인트 선물 하한은 1~" + MAX_POINTS + " 사이의 정수여야 합니다."),
                MAX.definition("한 번에 선물할 수 있는 가장 많은 포인트",
                        "포인트 선물 상한은 1~" + MAX_POINTS + " 사이의 정수여야 합니다."),
                LEVEL.definition("포인트를 선물할 수 있는 가장 낮은 회원 레벨",
                        "포인트 선물 레벨은 2~100 사이의 정수여야 합니다."));
    }

    /** None while gifting is off. */
    @Override
    @Transactional(readOnly = true)
    public List<AppliedLimit> appliedLimits() {
        return open() ? List.of(AppliedLimit.feature(180, "포인트", "선물하기", AppliedLimit.PER_MEMBER,
                AppliedLimit.most(days.get() + "일", count.get(), "번"), AppliedLimit.UNTIL_THE_PERIOD_ENDS,
                COUNT_KEY)) : List.of();
    }

    /** Whether members may gift points now: the point system and gifting are both on. */
    @Transactional(readOnly = true)
    public boolean open() {
        return points.enabled() && enabled.get();
    }

    @Transactional(readOnly = true)
    public Rules rules() {
        int low = min.get();
        return new Rules(fee.get(), days.get(), count.get(), low, Math.max(low, max.get()), level.get(),
                Math.max(0, -points.messageSend()));
    }

    /**
     * The gift rules now.
     *
     * @param feePercent the fee the giver pays on top, percent of the gift (rounded down)
     * @param limitDays  the days the gifts are counted in (from now back)
     * @param limitCount gifts a member may send in those days, 0 = no limit
     * @param minLevel    the lowest member level that may give
     * @param messageCost what sending a message costs ({@code point.message_send} when negative), paid when the gift
     *                    goes with a message
     */
    public record Rules(int feePercent, int limitDays, int limitCount, int min, int max, int minLevel, int messageCost) {

        /** "1일에 3번", "3일에 1번". */
        public String limitText() {
            return limitDays + "일에 " + limitCount + "번";
        }

        public long fee(long points) {
            return points * feePercent / 100;
        }
    }
}
