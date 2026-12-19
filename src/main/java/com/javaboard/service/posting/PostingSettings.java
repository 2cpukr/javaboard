package com.javaboard.service.posting;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.DurationText;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Limits on writing, against spam (group "작성 제한"): for posts and comments, rules of several time windows for members,
 * for new members (on top), per visitor IP and for all visitors together; how long after signing up a member may
 * write a post, a comment or a message; how many days a member counts as new; and new members' daily messages.
 * The seeded rules and new-member days are turned off with {@code javaboard.posting.default-limits=false} (tests,
 * which write many posts quickly with brand-new members, start without limits and set the ones they check).
 */
@Component
public class PostingSettings implements SiteSettingDefinitions {

    /** Whose writing a list of rules limits. */
    public enum Audience {
        MEMBER("limits", "회원"),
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
            "posting.comment_new_member_limits", "1분 3\n1일 30",
            "posting.comment_visitor_limits", "1분 2\n1일 20",
            "posting.comment_visitor_total_limits", "1시간 100");

    private final Map<String, String> defaultRules = new HashMap<>();
    private final int defaultNewMemberDays;
    private final Map<String, CachedSetting<List<RateRule>>> rules = new HashMap<>();
    private final Map<String, CachedSetting<Duration>> waits = new HashMap<>();
    private final CachedSetting<Integer> newMemberDays;
    private final CachedSetting<Integer> newMemberMessages;

    public PostingSettings(SiteSettingRepository repository,
                           @Value("${javaboard.posting.default-limits:true}") boolean defaultLimits,
                           @Value("${javaboard.posting.settings-cache-ttl:60s}") Duration cacheTtl) {
        defaultNewMemberDays = defaultLimits ? 3 : 0;
        for (var entry : SEEDED_RULES.entrySet()) {
            defaultRules.put(entry.getKey(), defaultLimits ? entry.getValue() : "");
            rules.put(entry.getKey(), new CachedSetting<>(repository, entry.getKey(), RateRule::parse,
                    RateRule.parse(defaultRules.get(entry.getKey())).orElseThrow(), cacheTtl));
        }
        for (var kind : PostingKind.values()) {
            waits.put(waitKey(kind), new CachedSetting<>(repository, waitKey(kind), DurationText::parse, Duration.ZERO, cacheTtl));
        }
        newMemberDays = new CachedSetting<>(repository, NEW_MEMBER_DAYS_KEY,
                value -> Optional.of(SiteSettingDefinition.clampedNumber(value, 0, MAX_NEW_MEMBER_DAYS, defaultNewMemberDays)),
                defaultNewMemberDays, cacheTtl);
        newMemberMessages = new CachedSetting<>(repository, NEW_MEMBER_MESSAGES_KEY,
                value -> Optional.of(SiteSettingDefinition.clampedNumber(value, 1, MAX_MESSAGES, 5)), 5, cacheTtl);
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
        definitions.add(SiteSettingDefinition.number(NEW_MEMBER_DAYS_KEY, defaultNewMemberDays, 0, MAX_NEW_MEMBER_DAYS,
                "새 회원 기간(가입 후 일, 0이면 새 회원 제한 없음)",
                "새 회원 기간은 0~" + MAX_NEW_MEMBER_DAYS + " 사이의 정수여야 합니다."));
        for (var kind : PostingKind.values()) {
            definitions.add(DurationText.setting(waitKey(kind),
                    "가입 후 " + kind.label() + " 쓰기까지 기다리는 기간(예: 30분, 1일, 0이면 바로)"));
        }
        for (var kind : List.of(PostingKind.ARTICLE, PostingKind.COMMENT)) {
            for (var audience : Audience.values()) {
                var key = rulesKey(kind, audience);
                definitions.add(new SiteSettingDefinition(key, "STRING", defaultRules.get(key),
                        audience.label + " " + kind.label() + " 쓰기 제한(한 줄에 '기간 개수', 예: 1분 5, 비우면 제한 없음)",
                        value -> RateRule.parse(value).map(RateRule::join), RateRule.INVALID));
            }
        }
        definitions.add(SiteSettingDefinition.number(NEW_MEMBER_MESSAGES_KEY, 5, 1, MAX_MESSAGES,
                "새 회원이 24시간 동안 보낼 수 있는 쪽지 수(쪽지 하루 한도보다 크면 그 한도)",
                "새 회원 쪽지 한도는 1~" + MAX_MESSAGES + " 사이의 정수여야 합니다."));
        return definitions;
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

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        Optional.ofNullable(rules.get(event.key())).ifPresent(CachedSetting::evict);
        Optional.ofNullable(waits.get(event.key())).ifPresent(CachedSetting::evict);
        if (NEW_MEMBER_DAYS_KEY.equals(event.key())) {
            newMemberDays.evict();
        }
        if (NEW_MEMBER_MESSAGES_KEY.equals(event.key())) {
            newMemberMessages.evict();
        }
    }
}
