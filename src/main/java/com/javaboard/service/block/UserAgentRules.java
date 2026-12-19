package com.javaboard.service.block;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.repository.settings.SiteSettingRepository;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SettingLines;
import com.javaboard.service.settings.SiteSettingChangedEvent;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * The User-Agents administrators block (/admin/bot-block): site setting {@value #RULES_KEY}, one rule per line, a
 * request is blocked when its User-Agent contains a rule ignoring case (e.g. "python-requests"); and
 * {@value #BLOCK_EMPTY_KEY}, blocking requests without a User-Agent. Rules are at least {@value #MIN_LENGTH} characters
 * so one letter cannot block everyone. Read through a short cache, emptied when saved; when they cannot be read nothing
 * is blocked.
 */
@Component
public class UserAgentRules implements SiteSettingDefinitions {

    public static final String RULES_KEY = "bot_block.user_agents";
    public static final String BLOCK_EMPTY_KEY = "bot_block.block_empty";
    public static final int MAX_RULES = 200;
    public static final int MIN_LENGTH = 3;
    public static final int MAX_LENGTH = 100;
    /** The rule name a blocked request without a User-Agent is counted under. */
    public static final String EMPTY_RULE = "(빈 User-Agent)";
    public static final String INVALID = "차단할 User-Agent는 한 줄에 하나씩, " + MIN_LENGTH + "~" + MAX_LENGTH + "자로 "
            + MAX_RULES + "개까지 입력하세요.";
    private static final Logger log = LoggerFactory.getLogger(UserAgentRules.class);

    private final CachedSetting<List<String>> rules;
    private final CachedSetting<Boolean> blockEmpty;

    public UserAgentRules(SiteSettingRepository repository,
                          @Value("${javaboard.bot-block.cache-ttl:30s}") Duration cacheTtl) {
        this.rules = new CachedSetting<>(repository, RULES_KEY, UserAgentRules::parse, List.of(), cacheTtl);
        this.blockEmpty = new CachedSetting<>(repository, BLOCK_EMPTY_KEY,
                value -> Optional.of(Boolean.parseBoolean(value)), false, cacheTtl);
    }

    /** The rules of a typed list: trimmed, in order, repeats (ignoring case) merged; empty when one is too short or long. */
    public static Optional<List<String>> parse(String value) {
        return SettingLines.parse(value, MAX_RULES, MAX_LENGTH, rule -> rule.toLowerCase(Locale.ROOT))
                .filter(list -> list.stream().allMatch(rule -> rule.length() >= MIN_LENGTH));
    }

    @Override
    public String settingGroup() {
        return SettingGroups.BOT;
    }

    @Override
    public String settingsPage() {
        return "/admin/bot-block";
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(
                new SiteSettingDefinition(RULES_KEY, "STRING", "",
                        "차단할 User-Agent (한 줄에 하나, 포함되면 차단, 대소문자 무시, 관리자 > 봇 차단 화면에서 수정)",
                        value -> parse(value).map(SettingLines::join), INVALID),
                SiteSettingDefinition.bool(BLOCK_EMPTY_KEY, false, "User-Agent가 없는 요청 차단 (관리자 > 봇 차단 화면에서 수정)"));
    }

    public List<String> rules() {
        return rules.get();
    }

    public boolean blocksEmpty() {
        return blockEmpty.get();
    }

    /** The rule that blocks this User-Agent ({@link #EMPTY_RULE} for none), if any. */
    public Optional<String> match(String userAgent) {
        try {
            if (userAgent == null || userAgent.isBlank()) {
                return blocksEmpty() ? Optional.of(EMPTY_RULE) : Optional.empty();
            }
            return matching(rules(), userAgent);
        } catch (RuntimeException e) {
            log.warn("Could not read the blocked User-Agents, blocking none: {}", e.toString());
            return Optional.empty();
        }
    }

    /** The first of {@code rules} that {@code userAgent} contains, ignoring case. */
    public static Optional<String> matching(List<String> rules, String userAgent) {
        var lower = userAgent.toLowerCase(Locale.ROOT);
        return rules.stream().filter(rule -> lower.contains(rule.toLowerCase(Locale.ROOT))).findFirst();
    }

    @TransactionalEventListener
    public void onSaved(SiteSettingChangedEvent event) {
        if (RULES_KEY.equals(event.key())) {
            rules.evict();
        } else if (BLOCK_EMPTY_KEY.equals(event.key())) {
            blockEmpty.evict();
        }
    }
}
