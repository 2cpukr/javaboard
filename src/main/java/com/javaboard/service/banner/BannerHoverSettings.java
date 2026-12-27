package com.javaboard.service.banner;

import com.javaboard.domain.banner.BannerHover;
import com.javaboard.domain.banner.BannerSlot;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * The mouse effect of each banner slot (setting {@value #KEY}: {@code HOME_TOP=lift,BOARD_TOP=zoom}; a slot left out
 * has none, as at first). Administrators choose it on the banner slots screen ({@link BannerHoverAdmin}).
 */
@Component
public class BannerHoverSettings implements SiteSettingDefinitions {

    public static final String KEY = "banner.hover_effects";

    private final CachedSetting<Map<BannerSlot, BannerHover>> effects;

    public BannerHoverSettings(SettingCache cache) {
        this.effects = cache.of(KEY, BannerHoverSettings::parse, Map.of());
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
        return List.of(new SiteSettingDefinition(KEY, "STRING", "",
                "배너 위치마다 마우스를 올렸을 때의 효과(위치=효과를 쉼표로, 효과는 lift 떠오르기, zoom 그림 커지기, edge 테두리 색, 없는 위치는 효과 없음)",
                value -> parse(value).map(BannerHoverSettings::format), "배너 위치와 효과를 HOME_TOP=lift 모양으로 쓰세요."));
    }

    @Transactional(readOnly = true)
    public BannerHover of(BannerSlot slot) {
        return all().getOrDefault(slot, BannerHover.NONE);
    }

    /** The slots that have an effect. */
    @Transactional(readOnly = true)
    public Map<BannerSlot, BannerHover> all() {
        return effects.get();
    }

    /** {@code effects} as stored, in the slots' order. */
    static String format(Map<BannerSlot, BannerHover> effects) {
        return effects.entrySet().stream().filter(entry -> entry.getValue() != BannerHover.NONE)
                .sorted(Map.Entry.comparingByKey())
                .map(entry -> entry.getKey().name() + "=" + entry.getValue().id()).collect(Collectors.joining(","));
    }

    /** Empty when a slot or an effect is unknown. */
    private static Optional<Map<BannerSlot, BannerHover>> parse(String value) {
        var effects = new EnumMap<BannerSlot, BannerHover>(BannerSlot.class);
        for (var part : (value == null ? "" : value).split(",")) {
            if (part.isBlank()) {
                continue;
            }
            var pair = part.strip().split("=", 2);
            var slot = BannerSlot.of(pair[0].strip());
            var hover = pair.length < 2 ? Optional.<BannerHover>empty()
                    : BannerHover.of(pair[1].strip().toLowerCase(Locale.ROOT));
            if (slot.isEmpty() || hover.isEmpty()) {
                return Optional.empty();
            }
            effects.put(slot.get(), hover.get());
        }
        return Optional.of(effects);
    }
}
