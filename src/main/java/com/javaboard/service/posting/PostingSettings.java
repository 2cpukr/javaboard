package com.javaboard.service.posting;

import com.javaboard.service.settings.AppliedLimit;
import com.javaboard.service.settings.AppliedLimits;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.NumberSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.DurationText;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Limits on writing, against spam (group "작성 제한"): for posts and comments, rules of several time windows for members,
 * for new members (on top), per visitor IP and for all visitors together; how long after signing up a member may
 * write a post, a comment or a message; how many days a member counts as new; and new members' daily messages.
 * The seeded rules, new-member days and wait are turned off with {@code javaboard.posting.default-limits=false} (tests,
 * which write many posts quickly with brand-new members, start without limits and set the ones they check).
 */
@Component
public class PostingSettings implements SiteSettingDefinitions, AppliedLimits {

    /** Whose writing a list of rules limits. */
    public enum Audience {
        MEMBER("limits", "회원(게시판 관리자와 관리자 계정은 제한 없음)"),
        NEW_MEMBER("new_member_limits", "새 회원(회원 제한에 더해)"),
        VISITOR_IP("visitor_limits", "비회원 IP마다"),
        VISITORS("visitor_total_limits", "비회원 전체 합계");

        private final String suffix;
        private final String label;

        Audience(String suffix, String label) {
            this.suffix = suffix;
            this.label = label;
        }
    }

    public static final String NEW_MEMBER_DAYS_KEY = "posting.new_member_days";
    public static final String NEW_MEMBER_MESSAGES_KEY = "posting.new_member_message_daily_limit";
    static final int MAX_NEW_MEMBER_DAYS = 365;
    static final int MAX_MESSAGES = 10_000;
    private static final Map<String, String> SEEDED_RULES = Map.of(
            "posting.article_limits", "1분 3\n1시간 20\n1일 50",
            "posting.article_new_member_limits", "10분 1\n1일 5",
            "posting.article_visitor_limits", "10분 1\n1일 5",
            "posting.article_visitor_total_limits", "1시간 30",
            "posting.comment_limits", "1분 10\n1일 200",
            "posting.comment_new_member_limits", "1분 1\n1일 5",
            "posting.comment_visitor_limits", "1분 2\n1일 20",
            "posting.comment_visitor_total_limits", "1시간 100");
    /** How long after signing up a member waits to write a post; comments and messages start without a wait. */
    private static final Duration SEEDED_ARTICLE_WAIT = Duration.ofMinutes(60);
    private static final NumberSetting NEW_MEMBER_MESSAGES = new NumberSetting(NEW_MEMBER_MESSAGES_KEY, 5,
            1, MAX_MESSAGES);

    private final Map<String, String> defaultRules = new HashMap<>();
    private final Map<PostingKind, Duration> defaultWaits = new EnumMap<>(PostingKind.class);
    private final NumberSetting newMemberDaysSetting;
    private final Map<String, CachedSetting<List<RateRule>>> rules = new HashMap<>();
    private final Map<String, CachedSetting<Duration>> waits = new HashMap<>();
    private final CachedSetting<Integer> newMemberDays;
    private final CachedSetting<Integer> newMemberMessages;

    public PostingSettings(SettingCache cache,
                           @Value("${javaboard.posting.default-limits:true}") boolean defaultLimits) {
        newMemberDaysSetting = new NumberSetting(NEW_MEMBER_DAYS_KEY, defaultLimits ? 3 : 0, 0, MAX_NEW_MEMBER_DAYS);
        for (var entry : SEEDED_RULES.entrySet()) {
            defaultRules.put(entry.getKey(), defaultLimits ? entry.getValue() : "");
            rules.put(entry.getKey(), cache.of(entry.getKey(), RateRule::parse,
                    RateRule.parse(defaultRules.get(entry.getKey())).orElseThrow()));
        }
        for (var kind : PostingKind.values()) {
            defaultWaits.put(kind, defaultLimits && kind == PostingKind.ARTICLE ? SEEDED_ARTICLE_WAIT : Duration.ZERO);
            waits.put(waitKey(kind), cache.of(waitKey(kind), DurationText::parse, defaultWaits.get(kind)));
        }
        newMemberDays = cache.number(newMemberDaysSetting);
        newMemberMessages = cache.number(NEW_MEMBER_MESSAGES);
    }

    public static String rulesKey(PostingKind kind, Audience audience) {
        return "posting." + kind.name().toLowerCase(Locale.ROOT) + "_" + audience.suffix;
    }

    public static String waitKey(PostingKind kind) {
        return "posting." + kind.name().toLowerCase(Locale.ROOT) + "_wait";
    }

    @Override
    public String settingGroup() {
        return SettingGroups.POSTING;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        var definitions = new ArrayList<SiteSettingDefinition>();
        definitions.add(newMemberDaysSetting.definition(
                "새 회원으로 볼 기간(가입 후 일): 이 동안 새 회원 글·댓글 쓰기 제한과 새 회원 쪽지 수를 함께 적용 (0이면 새 회원 제한 없음)",
                "새 회원 기간은 0~" + MAX_NEW_MEMBER_DAYS + " 사이의 정수여야 합니다."));
        for (var kind : PostingKind.values()) {
            definitions.add(DurationText.setting(waitKey(kind),
                    "가입 후 " + kind.label() + " 쓰기까지 기다리는 기간(예: 30분, 1일, 0이면 바로, 관리자 계정은 기다리지 않음)", defaultWaits.get(kind)));
        }
        for (var kind : List.of(PostingKind.ARTICLE, PostingKind.COMMENT)) {
            for (var audience : Audience.values()) {
                var key = rulesKey(kind, audience);
                definitions.add(new SiteSettingDefinition(key, "STRING", defaultRules.get(key),
                        audience.label + " " + kind.label() + " 쓰기 제한(한 줄에 '기간 개수', 예: 1분 5, 여러 줄이면 모두 적용, 비우면 제한 없음)",
                        value -> RateRule.parse(value).map(RateRule::join), RateRule.INVALID));
            }
        }
        definitions.add(NEW_MEMBER_MESSAGES.definition(
                "새 회원이 24시간 동안 보낼 수 있는 쪽지 수(쪽지 하루 한도 message.daily_send_limit보다 크면 그 한도)",
                "새 회원 쪽지 한도는 1~" + MAX_MESSAGES + " 사이의 정수여야 합니다."));
        return definitions;
    }

    @Override
    @Transactional(readOnly = true)
    public List<AppliedLimit> appliedLimits() {
        var limits = new ArrayList<AppliedLimit>();
        int days = newMemberDays();
        for (var kind : List.of(PostingKind.ARTICLE, PostingKind.COMMENT)) {
            for (var audience : Audience.values()) {
                if (audience == Audience.NEW_MEMBER && days == 0) {
                    continue;
                }
                limits.add(AppliedLimit.feature(130 + 10 * kind.ordinal() + audience.ordinal(), kind.label() + " 쓰기",
                        switch (audience) {
                            case MEMBER -> "회원";
                            case NEW_MEMBER -> newMember(days);
                            case VISITOR_IP -> "비회원";
                            case VISITORS -> "비회원 모두 합쳐";
                        }, switch (audience) {
                            case MEMBER, NEW_MEMBER -> AppliedLimit.PER_MEMBER;
                            case VISITOR_IP -> AppliedLimit.PER_ADDRESS;
                            case VISITORS -> AppliedLimit.WHOLE_SITE;
                        }, RateRule.texts(rules(kind, audience), "개"), AppliedLimit.UNTIL_THE_PERIOD_ENDS,
                        rulesKey(kind, audience)));
            }
        }
        if (days > 0) {
            limits.add(AppliedLimit.feature(151, "쪽지", newMember(days), AppliedLimit.PER_MEMBER,
                    AppliedLimit.most("24시간", newMemberMessages(), "통"), AppliedLimit.UNTIL_THE_PERIOD_ENDS,
                    NEW_MEMBER_MESSAGES_KEY));
        }
        return limits;
    }

    private static String newMember(int days) {
        return "새 회원(가입 후 " + days + "일)";
    }

    @Transactional(readOnly = true)
    public List<RateRule> rules(PostingKind kind, Audience audience) {
        var setting = rules.get(rulesKey(kind, audience));
        return setting == null ? List.of() : setting.get();
    }

    @Transactional(readOnly = true)
    public Duration waitAfterSignUp(PostingKind kind) {
        return waits.get(waitKey(kind)).get();
    }

    @Transactional(readOnly = true)
    public int newMemberDays() {
        return newMemberDays.get();
    }

    @Transactional(readOnly = true)
    public int newMemberMessages() {
        return newMemberMessages.get();
    }
}
