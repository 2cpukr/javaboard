package com.javaboard.service.block;

import com.javaboard.exception.BusinessException;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SettingLines;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/**
 * The reasons the IP block dialog offers to press instead of typing (/admin/ip-blocks, "차단 사유"; user decision
 * 2027-01-01): site setting {@value #KEY}, one per line in the order shown, none when it is empty. A block keeps its
 * reason as text, so taking one from the list changes no block, and a reason typed on a block is not added to it.
 */
@Component
public class IpBlockReasons implements SiteSettingDefinitions {

    public static final String KEY = "ip_block.reasons";
    public static final int MAX_REASONS = 20;
    public static final int MAX_LENGTH = 30;
    static final String DEFAULT = "데이터센터\n수집 봇\n공격 시도\n광고 글";
    private static final String INVALID = "차단 사유는 한 줄에 하나씩 " + MAX_REASONS + "개까지, 한 줄에 " + MAX_LENGTH + "자까지 입력하세요.";

    private final CachedSetting<List<String>> reasons;

    public IpBlockReasons(SettingCache settings) {
        this.reasons = settings.of(KEY, IpBlockReasons::parse, parse(DEFAULT).orElseThrow());
    }

    static Optional<List<String>> parse(String value) {
        return SettingLines.parse(value, MAX_REASONS, MAX_LENGTH, line -> line);
    }

    /** The list typed one per line, as it is stored: 400 when it is too long. */
    static String checked(String typed) {
        return parse(typed).map(SettingLines::join)
                .orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, "reasons", INVALID));
    }

    @Override
    public String settingGroup() {
        return SettingGroups.REPORT;
    }

    @Override
    public String settingsPage() {
        return "/admin/" + IpBlockAdminService.MENU;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(new SiteSettingDefinition(KEY, "STRING", DEFAULT,
                "IP를 차단할 때 눌러서 고르는 사유 (한 줄에 하나, 관리자 > IP 차단 화면에서 수정)",
                value -> parse(value).map(SettingLines::join), INVALID));
    }

    public List<String> all() {
        return reasons.get();
    }
}
