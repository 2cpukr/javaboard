package com.javaboard.service.posting;

import com.javaboard.service.settings.AppliedLimit;
import com.javaboard.service.settings.AppliedLimits;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.DurationText;
import com.javaboard.service.settings.NumberSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * What applies to new members only, in their own settings group so they are not read together with everyone's limits
 * ({@link PostingSettings}): how long after signing up a member may write a post, a comment or a message; how many
 * days a member counts as new; and new members' posts, comments (on top of the member rules) and daily messages. The
 * seeded rules, new-member days and waits are turned off with {@code javaboard.posting.default-limits=false}.
 */
@Component
public class NewMemberSettings implements SiteSettingDefinitions, AppliedLimits {

    public static final String DAYS_KEY = "posting.new_member_days";
    public static final String MESSAGES_KEY = "posting.new_member_message_daily_limit";
    static final int MAX_DAYS = 365;
    static final int MAX_MESSAGES = 10_000;
    private static final int SEEDED_DAYS = 7;
    private static final List<PostingKind> COUNTED = List.of(PostingKind.ARTICLE, PostingKind.COMMENT);
    private static final Map<PostingKind, String> SEEDED_RULES = Map.of(
            PostingKind.ARTICLE, "10분 1\n1일 5",
            PostingKind.COMMENT, "10분 1\n1일 5");
    /** How long after signing up a member waits to write a post, a comment or a message (user decision 2026-12-27). */
    private static final Duration SEEDED_WAIT = Duration.ofMinutes(60);
    private static final NumberSetting MESSAGES = new NumberSetting(MESSAGES_KEY, 5, 1, MAX_MESSAGES);

    private final NumberSetting daysSetting;
    private final Map<PostingKind, String> defaultRules = new EnumMap<>(PostingKind.class);
    private final Duration defaultWait;
    private final Map<PostingKind, CachedSetting<List<RateRule>>> rules = new EnumMap<>(PostingKind.class);
    private final Map<PostingKind, CachedSetting<Duration>> waits = new EnumMap<>(PostingKind.class);
    private final CachedSetting<Integer> days;
    private final CachedSetting<Integer> messages;

    public NewMemberSettings(SettingCache cache,
                             @Value("${javaboard.posting.default-limits:true}") boolean defaultLimits) {
        daysSetting = new NumberSetting(DAYS_KEY, defaultLimits ? SEEDED_DAYS : 0, 0, MAX_DAYS);
        for (var kind : COUNTED) {
            defaultRules.put(kind, defaultLimits ? SEEDED_RULES.get(kind) : "");
            rules.put(kind, cache.of(rulesKey(kind), RateRule::parse,
                    RateRule.parse(defaultRules.get(kind)).orElseThrow()));
        }
        defaultWait = defaultLimits ? SEEDED_WAIT : Duration.ZERO;
        for (var kind : PostingKind.values()) {
            waits.put(kind, cache.of(waitKey(kind), DurationText::parse, defaultWait));
        }
        days = cache.number(daysSetting);
        messages = cache.number(MESSAGES);
    }

    static String rulesKey(PostingKind kind) {
        return "posting." + kind.name().toLowerCase(Locale.ROOT) + "_new_member_limits";
    }

    static String waitKey(PostingKind kind) {
        return "posting." + kind.name().toLowerCase(Locale.ROOT) + "_wait";
    }

    @Override
    public String settingGroup() {
        return SettingGroups.NEW_MEMBER;
    }

    /**
     * From signing up on: the waits (also before reporting and blocking, which {@code ReportRules} and
     * {@code BlockRules} own), then how long the member counts as new and what applies meanwhile.
     */
    @Override
    public List<String> startingOrder() {
        return List.of(waitKey(PostingKind.ARTICLE), waitKey(PostingKind.COMMENT), waitKey(PostingKind.MESSAGE),
                "report.member_days", "block.member_days", DAYS_KEY, rulesKey(PostingKind.ARTICLE),
                rulesKey(PostingKind.COMMENT), MESSAGES_KEY);
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        var definitions = new ArrayList<SiteSettingDefinition>();
        for (var kind : PostingKind.values()) {
            definitions.add(DurationText.setting(waitKey(kind),
                    "가입 후 " + kind.label() + " 쓰기까지 기다리는 기간(예: 30분, 1일, 0이면 바로, 관리자 계정은 기다리지 않음)",
                    defaultWait));
        }
        definitions.add(daysSetting.definition(
                "새 회원으로 볼 기간(가입 후 일): 이 동안 새 회원 글·댓글 쓰기 제한과 새 회원 쪽지 수를 함께 적용 (0이면 새 회원 제한 없음)",
                "새 회원 기간은 0~" + MAX_DAYS + " 사이의 정수여야 합니다."));
        for (var kind : COUNTED) {
            definitions.add(PostingSettings.rulesSetting(rulesKey(kind), defaultRules.get(kind),
                    "새 회원(회원 제한에 더해)", kind));
        }
        definitions.add(MESSAGES.definition(
                "새 회원이 24시간 동안 보낼 수 있는 쪽지 수(쪽지 하루 한도 message.daily_send_limit보다 크면 그 한도)",
                "새 회원 쪽지 한도는 1~" + MAX_MESSAGES + " 사이의 정수여야 합니다."));
        return definitions;
    }

    /** Next to the member rules of the same kind ({@link PostingSettings#appliedLimits}). */
    @Override
    @Transactional(readOnly = true)
    public List<AppliedLimit> appliedLimits() {
        int newDays = days();
        if (newDays == 0) {
            return List.of();
        }
        var who = "새 회원(가입 후 " + newDays + "일)";
        var limits = new ArrayList<AppliedLimit>();
        for (var kind : COUNTED) {
            limits.add(AppliedLimit.feature(131 + 10 * kind.ordinal(), kind.label() + " 쓰기", who,
                    AppliedLimit.PER_MEMBER, RateRule.texts(rules(kind), "개"), AppliedLimit.UNTIL_THE_PERIOD_ENDS,
                    rulesKey(kind)));
        }
        limits.add(AppliedLimit.feature(151, "쪽지", who, AppliedLimit.PER_MEMBER,
                AppliedLimit.most("24시간", messagesPerDay(), "통"), AppliedLimit.UNTIL_THE_PERIOD_ENDS, MESSAGES_KEY));
        return limits;
    }

    @Transactional(readOnly = true)
    public List<RateRule> rules(PostingKind kind) {
        var setting = rules.get(kind);
        return setting == null ? List.of() : setting.get();
    }

    @Transactional(readOnly = true)
    public Duration waitAfterSignUp(PostingKind kind) {
        return waits.get(kind).get();
    }

    /** How many days after signing up a member counts as new; 0 when nobody does. */
    @Transactional(readOnly = true)
    public int days() {
        return days.get();
    }

    @Transactional(readOnly = true)
    public int messagesPerDay() {
        return messages.get();
    }
}
