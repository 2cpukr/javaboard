package com.javaboard.service.banner;

import com.javaboard.domain.banner.BannerSlot;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The banner slots an administrator switched off (setting {@value #KEY}: {@code SIDEBAR_BOTTOM,HEADER_LARGE}; none at
 * first): no banner shows there, on the site or in the app, whatever its group and period. And those where the first
 * banner stays instead of all taking turns (setting {@value #FIXED_KEY}). Both are changed on the banner slots screen ({@link BannerSlotSwitches}).
 */
@Component
public class BannerSlotSettings implements SiteSettingDefinitions {

    public static final String KEY = "banner.slots_off";

    /** The slots that keep showing their first banner; in the others the banners take turns. */
    public static final String FIXED_KEY = "banner.slots_fixed";

    private final CachedSetting<Set<BannerSlot>> off;
    private final CachedSetting<Set<BannerSlot>> fixed;

    public BannerSlotSettings(SettingCache cache) {
        this.off = cache.of(KEY, BannerSlotSettings::parse, Set.of());
        this.fixed = cache.of(FIXED_KEY, BannerSlotSettings::parse, Set.of());
    }

    @Override
    public String settingGroup() {
        return SettingGroups.BANNER;
    }

    @Override
    public String settingsPage() {
        return "/admin/banner-slots";
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(slots(KEY, "꺼 둔 배너 위치(쉼표로, 비우면 모두 켜짐). 끈 위치의 배너는 사이트와 앱에 나오지 않습니다."),
                slots(FIXED_KEY, "배너가 여러 개일 때 맨 앞 하나만 보이는 위치(쉼표로). 나머지 위치는 노출 비율대로 번갈아 하나씩 나옵니다."));
    }

    private static SiteSettingDefinition slots(String key, String description) {
        return new SiteSettingDefinition(key, "STRING", "", description, value -> parse(value).map(BannerSlotSettings::format), "배너 위치를 SIDEBAR_BOTTOM,HEADER_LARGE 모양으로 쓰세요.");
    }

    @Transactional(readOnly = true)
    public Set<BannerSlot> off() {
        return off.get();
    }

    @Transactional(readOnly = true)
    public Set<BannerSlot> fixed() {
        return fixed.get();
    }

    /** {@code slots} as stored, in their order. */
    static String format(Collection<BannerSlot> slots) {
        return slots.stream().sorted().map(BannerSlot::name).collect(Collectors.joining(","));
    }

    /** Empty when a slot is unknown. */
    private static Optional<Set<BannerSlot>> parse(String value) {
        var slots = EnumSet.noneOf(BannerSlot.class);
        for (var part : (value == null ? "" : value).split(",")) {
            if (part.isBlank()) {
                continue;
            }
            var slot = BannerSlot.of(part.strip());
            if (slot.isEmpty()) {
                return Optional.empty();
            }
            slots.add(slot.get());
        }
        return Optional.of(slots);
    }
}
