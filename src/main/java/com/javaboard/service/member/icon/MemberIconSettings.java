package com.javaboard.service.member.icon;

import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.NumberSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * Nickname icons (group "회원"): {@value #ENABLED_KEY} (on by default for new sites; while off nobody uploads one and nicknames are
 * shown as text) and the size shown next to posts: height
 * {@value #HEIGHT_KEY} and widest {@value #MAX_WIDTH_KEY} (CSS pixels; the file is kept at twice that for sharp
 * screens). Templates use {@code @memberIconSettings}.
 */
@Component("memberIconSettings")
public class MemberIconSettings implements SiteSettingDefinitions {

    public static final String ENABLED_KEY = "member.icon_enabled";
    public static final String HEIGHT_KEY = "member.icon_height";
    public static final String MAX_WIDTH_KEY = "member.icon_max_width";
    private static final long MAX_BYTES = 20L * 1024 * 1024;
    private static final List<String> KEYS = List.of(ENABLED_KEY, HEIGHT_KEY, MAX_WIDTH_KEY);
    private static final SiteSettingDefinition ENABLED = SiteSettingDefinition.bool(ENABLED_KEY, true,
            "닉네임 아이콘 사용 (회원이 올린 그림을 닉네임 대신 보여 줌, 끄면 모두 닉네임 글자로)");

    private static final NumberSetting HEIGHT = new NumberSetting(HEIGHT_KEY, 20, 12, 64);
    private static final NumberSetting MAX_WIDTH = new NumberSetting(MAX_WIDTH_KEY, 80, 20, 320);

    private final CachedSetting<Boolean> enabled;
    private final CachedSetting<Integer> height;
    private final CachedSetting<Integer> maxWidth;

    public MemberIconSettings(SettingCache settings) {
        this.enabled = settings.flag(ENABLED);
        this.height = settings.number(HEIGHT);
        this.maxWidth = settings.number(MAX_WIDTH);
    }

    @Override
    public String settingGroup() {
        return SettingGroups.MEMBER;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(
                ENABLED,
                HEIGHT.definition("닉네임 아이콘 높이(px) (12~64, 기본 20, 옆으로 긴 그림은 그 70%, 바꾸면 이미 올린 아이콘도 다시 그림)",
                        "닉네임 아이콘 높이는 12~64 사이의 정수로 입력하세요."),
                MAX_WIDTH.definition("닉네임 아이콘 최대 너비(px) (20~320, 기본 80, 바꾸면 이미 올린 아이콘도 다시 그림)",
                        "닉네임 아이콘 최대 너비는 20~320 사이의 정수로 입력하세요."));
    }

    /** Reads the setting anew once it is saved; whether it is one that decides how icons are shown. */
    boolean evict(String key) {
        if (!KEYS.contains(key)) {
            return false;
        }
        enabled.evict();
        height.evict();
        maxWidth.evict();
        return true;
    }

    public boolean enabled() {
        return enabled.get();
    }

    /** The largest file taken; the site makes the picture small, so a phone's photo may come as it is. */
    public long maxBytes() {
        return MAX_BYTES;
    }

    /** Shown height in CSS pixels. */
    public int height() {
        return height.get();
    }

    /**
     * How high a picture of this shape is drawn inside {@link #height()}, in CSS pixels: a wide one, 2.5:1 or more, is
     * mostly a written name that fills its height, so it gets 70% (14 of 20, as high as a nickname in letters; user
     * decision 2026-12-28). One too long for {@link #maxWidth()} at that height comes out lower still.
     */
    public int drawnHeight(int pictureWidth, int pictureHeight) {
        return pictureWidth * 2L >= pictureHeight * 5L ? Math.round(height() * 0.7f) : height();
    }

    /** Widest shown width in CSS pixels. */
    public int maxWidth() {
        return maxWidth.get();
    }

    /** The shape that fills the place of a nickname, as "4:1"; {@code null} when that place is not a wide one. */
    public String wideShape() {
        var width = BigDecimal.valueOf(maxWidth()).divide(BigDecimal.valueOf(height()), 1, RoundingMode.HALF_UP);
        return width.compareTo(new BigDecimal("1.5")) < 0 ? null : width.stripTrailingZeros().toPlainString() + ":1";
    }
}
