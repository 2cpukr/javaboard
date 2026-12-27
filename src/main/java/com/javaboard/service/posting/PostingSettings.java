package com.javaboard.service.posting;

import com.javaboard.service.settings.AppliedLimit;
import com.javaboard.service.settings.AppliedLimits;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Limits on writing, against spam: for posts and comments, rules of several time windows for members, per visitor IP
 * and for all visitors together. What applies to new members is in {@link NewMemberSettings}. The seeded rules are
 * turned off with {@code javaboard.posting.default-limits=false} (tests, which write many posts quickly with brand-new
 * members, start without limits and set the ones they check).
 */
@Component
public class PostingSettings implements SiteSettingDefinitions, AppliedLimits {

    /** Whose writing a list of rules limits. */
    public enum Audience {
        MEMBER("limits", "회원(게시판 관리자와 관리자 계정은 제한 없음)"),
        VISITOR_IP("visitor_limits", "비회원 IP마다"),
        VISITORS("visitor_total_limits", "비회원 전체 합계");

        private final String suffix;
        private final String label;

        Audience(String suffix, String label) {
            this.suffix = suffix;
            this.label = label;
        }
    }

    private static final Map<String, String> SEEDED_RULES = Map.of(
            "posting.article_limits", "1분 3\n1시간 20\n1일 50",
            "posting.article_visitor_limits", "10분 1\n1일 5",
            "posting.article_visitor_total_limits", "1시간 30",
            "posting.comment_limits", "1분 10\n1일 200",
            "posting.comment_visitor_limits", "1분 2\n1일 20",
            "posting.comment_visitor_total_limits", "1시간 100");

    private final Map<String, String> defaultRules = new HashMap<>();
    private final Map<String, CachedSetting<List<RateRule>>> rules = new HashMap<>();

    public PostingSettings(SettingCache cache,
                           @Value("${javaboard.posting.default-limits:true}") boolean defaultLimits) {
        for (var entry : SEEDED_RULES.entrySet()) {
            defaultRules.put(entry.getKey(), defaultLimits ? entry.getValue() : "");
            rules.put(entry.getKey(), cache.of(entry.getKey(), RateRule::parse,
                    RateRule.parse(defaultRules.get(entry.getKey())).orElseThrow()));
        }
    }

    public static String rulesKey(PostingKind kind, Audience audience) {
        return "posting." + kind.name().toLowerCase(Locale.ROOT) + "_" + audience.suffix;
    }

    @Override
    public String settingGroup() {
        return SettingGroups.POSTING;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        var definitions = new ArrayList<SiteSettingDefinition>();
        for (var kind : List.of(PostingKind.ARTICLE, PostingKind.COMMENT)) {
            for (var audience : Audience.values()) {
                var key = rulesKey(kind, audience);
                definitions.add(rulesSetting(key, defaultRules.get(key), audience.label, kind));
            }
        }
        return definitions;
    }

    /** The setting of a list of rules, with how to type them. */
    static SiteSettingDefinition rulesSetting(String key, String defaultRules, String whose, PostingKind kind) {
        return new SiteSettingDefinition(key, "STRING", defaultRules, whose + " " + kind.label()
                + " 쓰기 제한(한 줄에 '기간 개수', 예: 1분 5, 여러 줄이면 모두 적용, 비우면 제한 없음)",
                value -> RateRule.parse(value).map(RateRule::join), RateRule.INVALID);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppliedLimit> appliedLimits() {
        var limits = new ArrayList<AppliedLimit>();
        for (var kind : List.of(PostingKind.ARTICLE, PostingKind.COMMENT)) {
            for (var audience : Audience.values()) {
                limits.add(AppliedLimit.feature(130 + 10 * kind.ordinal() + 2 * audience.ordinal(), kind.label() + " 쓰기",
                        switch (audience) {
                            case MEMBER -> "회원";
                            case VISITOR_IP -> "비회원";
                            case VISITORS -> "비회원 모두 합쳐";
                        }, switch (audience) {
                            case MEMBER -> AppliedLimit.PER_MEMBER;
                            case VISITOR_IP -> AppliedLimit.PER_ADDRESS;
                            case VISITORS -> AppliedLimit.WHOLE_SITE;
                        }, RateRule.texts(rules(kind, audience), "개"), AppliedLimit.UNTIL_THE_PERIOD_ENDS,
                        rulesKey(kind, audience)));
            }
        }
        return limits;
    }

    @Transactional(readOnly = true)
    public List<RateRule> rules(PostingKind kind, Audience audience) {
        var setting = rules.get(rulesKey(kind, audience));
        return setting == null ? List.of() : setting.get();
    }
}
