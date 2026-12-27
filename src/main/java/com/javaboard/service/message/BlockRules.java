package com.javaboard.service.message;

import com.javaboard.service.member.level.MemberLevels;
import com.javaboard.service.settings.AppliedLimit;
import com.javaboard.service.settings.AppliedLimits;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.NumberSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Whether members may block at all (off by default; turned off, blocks already made stay and may be lifted, only new
 * ones are refused) and who may block other members (차단하기), site settings kept by administrators and shown on the block page: a member
 * blocks only after some days since joining, from some level, with some points (when points are on), so many times
 * in some days, and up to so many members at once; and blocking costs some points (when points are on). Lifting a
 * block is free. A 0 turns a rule off (the level rule is off at 1). Enforced by
 * {@link BlockLimits}; the same rules hold everywhere a member blocks (the member menu, a received message, 차단 관리,
 * the app).
 */
@Component
public class BlockRules implements SiteSettingDefinitions, AppliedLimits {

    public static final String ENABLED_KEY = "block.enabled";
    public static final String MEMBER_DAYS_KEY = "block.member_days";
    public static final String MIN_LEVEL_KEY = "block.min_level";
    public static final String MIN_POINTS_KEY = "block.min_points";
    public static final String PERIOD_DAYS_KEY = "block.period_days";
    public static final String PERIOD_LIMIT_KEY = "block.period_limit";
    public static final String MAX_BLOCKS_KEY = "block.max_blocks";
    public static final String BLOCK_POINTS_KEY = "block.points";
    static final int MAX_DAYS = 3_650;
    static final int MAX_COUNT = 1_000;
    static final int MAX_POINTS = 10_000_000;

    private record Rule(String key, int fallback, int off, int min, int max, String label) {
    }

    private static final List<Rule> RULES = List.of(
            new Rule(MEMBER_DAYS_KEY, 90, 0, 0, MAX_DAYS, "가입하고 이 일수가 지나야 차단 가능(일, 0이면 바로)"),
            new Rule(MIN_LEVEL_KEY, MemberLevels.NEW_MEMBER, MemberLevels.VISITOR, MemberLevels.VISITOR, MemberLevels.LIMIT,
                    "이 레벨 이상이어야 차단 가능(레벨 1은 비회원처럼 다뤄 늘 안 됨)"),
            new Rule(MIN_POINTS_KEY, 0, 0, 0, MAX_POINTS, "포인트가 이만큼 있어야 차단 가능(포인트 시스템을 쓸 때, 0이면 제한 없음)"),
            new Rule(PERIOD_DAYS_KEY, 1, 1, 1, MAX_DAYS, "차단 횟수를 세는 기간(일)"),
            new Rule(PERIOD_LIMIT_KEY, 1, 0, 0, MAX_COUNT, "차단 횟수를 세는 기간(block.period_days)에 차단할 수 있는 횟수(회, 0이면 제한 없음)"),
            new Rule(MAX_BLOCKS_KEY, 10, 0, 0, MAX_COUNT, "차단 목록 최대 인원(명, 0이면 제한 없음)"),
            new Rule(BLOCK_POINTS_KEY, 1_000, 0, 0, MAX_POINTS, "차단할 때 내는 포인트(포인트 시스템을 쓸 때, 0이면 무료)"));

    private final Map<String, CachedSetting<Integer>> numbers = new LinkedHashMap<>();
    private final CachedSetting<Boolean> enabled;
    private final boolean defaultsOn;
    private final SiteSettingDefinition enabledSetting;

    /**
     * @param defaultsOn whether a new database starts with the rules on (their defaults) or off; tests start them off
     *                   so blocking tests do not run into each other, and the rule tests turn them on
     */
    public BlockRules(SettingCache cache, @Value("${javaboard.block.rules-on-by-default:true}") boolean defaultsOn,
                      @Value("${javaboard.block.enabled-by-default:false}") boolean enabledByDefault) {
        this.defaultsOn = defaultsOn;
        this.enabledSetting = SiteSettingDefinition.bool(ENABLED_KEY, enabledByDefault,
                "회원 차단 사용(끄면 새로 차단할 수 없고, 이미 한 차단은 그대로 두며 풀 수는 있음)");
        this.enabled = cache.flag(enabledSetting);
        for (var rule : RULES) {
            numbers.put(rule.key(), cache.number(setting(rule)));
        }
    }

    private NumberSetting setting(Rule rule) {
        return new NumberSetting(rule.key(), defaultsOn ? rule.fallback() : rule.off(), rule.min(), rule.max());
    }

    @Override
    public String settingGroup() {
        return SettingGroups.REPORT;
    }

    /** How long after signing up members may block is read with what else new members wait for. */
    @Override
    public String settingGroup(String key) {
        return MEMBER_DAYS_KEY.equals(key) ? SettingGroups.NEW_MEMBER : settingGroup();
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        var list = new ArrayList<SiteSettingDefinition>();
        list.add(enabledSetting);
        for (var rule : RULES) {
            list.add(setting(rule).definition(rule.label(),
                    rule.min() + "~" + rule.max() + " 사이의 정수여야 합니다."));
        }
        return List.copyOf(list);
    }

    /** None while blocking is off. */
    @Override
    @Transactional(readOnly = true)
    public List<AppliedLimit> appliedLimits() {
        return enabled() ? List.of(AppliedLimit.feature(171, "회원 차단", "차단하기", AppliedLimit.PER_MEMBER,
                AppliedLimit.most(periodDays() + "일", periodLimit(), "번"), AppliedLimit.UNTIL_THE_PERIOD_ENDS,
                PERIOD_LIMIT_KEY)) : List.of();
    }

    /** Whether members may block anyone now (off by default: turned on while disputes run high). */
    @Transactional(readOnly = true)
    public boolean enabled() { return enabled.get(); }

    @Transactional(readOnly = true)
    public int memberDays() { return number(MEMBER_DAYS_KEY); }

    @Transactional(readOnly = true)
    public int minLevel() { return number(MIN_LEVEL_KEY); }

    @Transactional(readOnly = true)
    public int minPoints() { return number(MIN_POINTS_KEY); }

    @Transactional(readOnly = true)
    public int periodDays() { return number(PERIOD_DAYS_KEY); }

    @Transactional(readOnly = true)
    public int periodLimit() { return number(PERIOD_LIMIT_KEY); }

    @Transactional(readOnly = true)
    public int maxBlocks() { return number(MAX_BLOCKS_KEY); }

    @Transactional(readOnly = true)
    public int blockPoints() { return number(BLOCK_POINTS_KEY); }

    private int number(String key) {
        return numbers.get(key).get();
    }
}
