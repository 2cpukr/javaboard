package com.javaboard.service.block;

import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SettingLines;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/**
 * The addresses administrators must not block (/admin/ip-blocks, "차단하면 안 되는 IP"; user decision 2026-12-26): site
 * setting {@value #KEY}, an IPv4 address or range per line, with why after it ({@link ProtectedAddress}). A block with
 * one of them in it is refused. It starts with the server's own address, which every visitor has when a proxy in front
 * does not pass theirs on. Only blocking looks at it: throttling counts these addresses like any other.
 */
@Component
public class ProtectedAddresses implements SiteSettingDefinitions {

    public static final String KEY = "ip_block.protected_addresses";
    public static final int MAX_ADDRESSES = 100;
    public static final String INVALID = "차단하면 안 되는 IP는 한 줄에 하나씩 " + MAX_ADDRESSES
            + "개까지, 192.168.1.1 또는 192.168.1.0/24 # 사무실처럼 입력하세요(IPv4, 대역은 /8~/32). 사유는 "
            + ProtectedAddress.MAX_REASON + "자까지이고 사유에 다른 IP는 적을 수 없습니다.";
    private static final String DEFAULT = "127.0.0.1";
    private static final int MAX_LINE = 40 + ProtectedAddress.MAX_REASON;

    private final CachedSetting<List<ProtectedAddress>> addresses;

    public ProtectedAddresses(SettingCache settings) {
        this.addresses = settings.of(KEY, ProtectedAddresses::parse, parse(DEFAULT).orElseThrow());
    }

    /** The lines of a typed list, in order, repeated addresses merged; empty when a line is wrong or there are too many. */
    static Optional<List<ProtectedAddress>> parse(String value) {
        return SettingLines.parse(value, MAX_ADDRESSES, MAX_LINE,
                        line -> ProtectedAddress.parse(line).map(address -> address.range().toString()).orElse(line))
                .map(lines -> lines.stream().map(ProtectedAddress::parse).toList())
                .filter(parsed -> parsed.stream().allMatch(Optional::isPresent))
                .map(parsed -> parsed.stream().flatMap(Optional::stream).toList());
    }

    /** The stored form: one per line, a range from its first address. */
    static String join(List<ProtectedAddress> addresses) {
        return SettingLines.join(addresses.stream().map(ProtectedAddress::line).toList());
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
                "차단하면 안 되는 IP (한 줄에 하나, 대역도 됨, # 뒤에 사유. IP 차단에 등록되지 않음, 스로틀링은 그대로, 관리자 > IP 차단 화면에서 수정)",
                value -> parse(value).map(ProtectedAddresses::join), INVALID));
    }

    public List<ProtectedAddress> addresses() {
        return addresses.get();
    }

    /** An address or range that must not be blocked and that blocking {@code range} would block, at least in part. */
    public Optional<ProtectedAddress> within(IpRange range) {
        return addresses().stream().filter(address -> range.overlaps(address.range())).findFirst();
    }
}
