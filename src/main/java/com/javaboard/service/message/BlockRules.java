package com.javaboard.service.message;

import com.javaboard.service.member.level.MemberLevels;
import com.javaboard.service.settings.CachedSetting;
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
import java.util.Optional;

/**
 * Who may block other members (차단하기), site settings kept by administrators and shown on the block page: a member
 * blocks only after some days since joining, from some level, with some points (when points are on), so many times
 * in some days, and up to so many members at once; and lifting a block costs: only some days after blocking, and
 * some points (when points are on). A 0 turns a rule off (the level rule is off at 1). Enforced by
 * {@link BlockLimits}; the same rules hold everywhere a member blocks (the member menu, a received message, 차단 관리,
 * the app).
 */
@Component
public class BlockRules implements SiteSettingDefinitions {

    public static final String MEMBER_DAYS_KEY = "block.member_days";
    public static final String MIN_LEVEL_KEY = "block.min_level";
    public static final String MIN_POINTS_KEY = "block.min_points";
    public static final String PERIOD_DAYS_KEY = "block.period_days";
    public static final String PERIOD_LIMIT_KEY = "block.period_limit";
    public static final String MAX_BLOCKS_KEY = "block.max_blocks";
    public static final String UNBLOCK_DAYS_KEY = "block.unblock_days";
    public static final String UNBLOCK_POINTS_KEY = "block.unblock_points";
    static final int MAX_DAYS = 3_650;
    static final int MAX_COUNT = 1_000;
    static final int MAX_POINTS = 10_000_000;

    private record Rule(String key, int fallback, int off, int min, int max, String label) {
    }

    private static final List<Rule> RULES = List.of(
            new Rule(MEMBER_DAYS_KEY, 90, 0, 0, MAX_DAYS, "가입하고 이 일수가 지나야 차단 가능(일, 0이면 바로)"),
            new Rule(MIN_LEVEL_KEY, MemberLevels.NEW_MEMBER, MemberLevels.VISITOR, MemberLevels.VISITOR, MemberLevels.LIMIT,
                    "이 레벨 이상이어야 차단 가능(레벨 1은 이용 정지라 늘 안 됨)"),
            new Rule(MIN_POINTS_KEY, 0, 0, 0, MAX_POINTS, "포인트가 이만큼 있어야 차단 가능(포인트 시스템을 쓸 때, 0이면 제한 없음)"),
            new Rule(PERIOD_DAYS_KEY, 1, 1, 1, MAX_DAYS, "차단 횟수를 세는 기간(일)"),
            new Rule(PERIOD_LIMIT_KEY, 1, 0, 0, MAX_COUNT, "위 기간에 차단할 수 있는 횟수(회, 0이면 제한 없음)"),
            new Rule(MAX_BLOCKS_KEY, 10, 0, 0, MAX_COUNT, "차단 목록 최대 인원(명, 0이면 제한 없음)"),
            new Rule(UNBLOCK_DAYS_KEY, 7, 0, 0, MAX_DAYS, "차단하고 이 일수가 지나야 차단 풀기 가능(일, 0이면 바로)"),
            new Rule(UNBLOCK_POINTS_KEY, 100, 0, 0, MAX_POINTS, "차단을 풀 때 내는 포인트(포인트 시스템을 쓸 때, 0이면 무료)"));

    private final Map<String, CachedSetting<Integer>> numbers = new LinkedHashMap<>();
    private final boolean defaultsOn;

    /**
     * @param defaultsOn whether a new database starts with the rules on (their defaults) or off; tests start them off
     *                   so blocking tests do not run into each other, and the rule tests turn them on
     */
    public BlockRules(SettingCache cache, @Value("${javaboard.block.rules-on-by-default:true}") boolean defaultsOn) {
        this.defaultsOn = defaultsOn;
        for (var rule : RULES) {
            int fallback = fallback(rule);
            numbers.put(rule.key(), cache.of(rule.key(),
                    value -> Optional.of(SiteSettingDefinition.clampedNumber(value, rule.min(), rule.max(), fallback)),
                    fallback));
        }
    }

    private int fallback(Rule rule) {
        return defaultsOn ? rule.fallback() : rule.off();
    }

    @Override
    public String settingGroup() {
        return SettingGroups.REPORT;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        var list = new ArrayList<SiteSettingDefinition>();
        for (var rule : RULES) {
            list.add(SiteSettingDefinition.number(rule.key(), fallback(rule), rule.min(), rule.max(), rule.label(),
                    rule.min() + "~" + rule.max() + " 사이의 정수여야 합니다."));
        }
        return List.copyOf(list);
    }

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
    public int unblockDays() { return number(UNBLOCK_DAYS_KEY); }

    @Transactional(readOnly = true)
    public int unblockPoints() { return number(UNBLOCK_POINTS_KEY); }

    private int number(String key) {
        return numbers.get(key).get();
    }
}
