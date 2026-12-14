package com.javaboard.service.block;

import com.javaboard.dto.block.BotBlockRequest;
import com.javaboard.dto.block.BotBlockView;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.settings.DisplayTime;
import com.javaboard.service.settings.SettingLines;
import com.javaboard.service.settings.SettingChanges;
import com.javaboard.service.settings.SiteSettingService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

/**
 * The bot block screen on the admin menu {@value #MENU}: blocked User-Agents, the empty User-Agent switch and
 * robots.txt. Each changed value is saved through {@link SiteSettingService}, so it is audited as
 * {@code SITE_SETTING_UPDATE} with its key (never the value) and the caches empty.
 */
@Service
public class BotBlockAdminService {

    public static final String MENU = "bot-block";

    private final UserAgentRules rules;
    private final RobotsTxt robotsTxt;
    private final BlockedAgentCounts counts;
    private final SettingChanges changes;
    private final DisplayTime displayTime;

    public BotBlockAdminService(UserAgentRules rules, RobotsTxt robotsTxt, BlockedAgentCounts counts,
                                SettingChanges changes, DisplayTime displayTime) {
        this.rules = rules;
        this.robotsTxt = robotsTxt;
        this.counts = counts;
        this.changes = changes;
        this.displayTime = displayTime;
    }

    @Transactional(readOnly = true)
    public BotBlockView view() {
        return view(rules.rules(), rules.blocksEmpty(), robotsTxt.text());
    }

    /** Saves what changed; nothing when a value is invalid (400 on its field). */
    @Transactional
    public BotBlockView update(BotBlockRequest request) {
        var newRules = UserAgentRules.parse(request.userAgents()).orElseThrow(() ->
                new BusinessException(HttpStatus.BAD_REQUEST, "userAgents", UserAgentRules.INVALID));
        var newRobots = RobotsTxt.normalize(request.robotsTxt()).orElseThrow(() ->
                new BusinessException(HttpStatus.BAD_REQUEST, "robotsTxt", RobotsTxt.INVALID));
        changes.saveIfChanged(UserAgentRules.RULES_KEY, SettingLines.join(rules.rules()), SettingLines.join(newRules),
                "STRING");
        changes.saveIfChanged(UserAgentRules.BLOCK_EMPTY_KEY, String.valueOf(rules.blocksEmpty()),
                String.valueOf(request.blockEmpty()), "BOOLEAN");
        changes.saveIfChanged(RobotsTxt.KEY, robotsTxt.text(), newRobots, "STRING");
        return view(newRules, request.blockEmpty(), newRobots);
    }

    private BotBlockView view(List<String> ruleList, boolean blockEmpty, String robots) {
        var snapshot = counts.snapshot();
        var names = new ArrayList<>(ruleList);
        if (blockEmpty || snapshot.containsKey(UserAgentRules.EMPTY_RULE)) {
            names.add(UserAgentRules.EMPTY_RULE);
        }
        snapshot.keySet().stream().filter(rule -> !names.contains(rule)).sorted().forEach(names::add);
        var rows = names.stream().map(rule -> {
            var count = snapshot.get(rule);
            return count == null ? new BotBlockView.RuleCount(rule, 0, null)
                    : new BotBlockView.RuleCount(rule, count.requests(), displayTime.format(count.last()));
        }).toList();
        return new BotBlockView(SettingLines.join(ruleList), ruleList.size(), UserAgentRules.MAX_RULES, blockEmpty,
                robots, rows, displayTime.format(counts.since()),
                RecommendedBotRules.RULES);
    }
}
