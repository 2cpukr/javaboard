package com.javaboard.service.settings;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * The look of the public and member pages ({@code site_settings.site.theme}), written into every page as
 * {@code <html data-theme="...">}: the colours, corners and the shape of cards, fields and page links change, the
 * layout does not. The themes are daisyUI themes built into site.css and themes.css (tailwind.site.config.js, src/main/tailwind):
 * javaboard's own colours (the default), several of daisyUI's, and examples in the look of Flowbite, TailAdmin, HyperUI
 * and Meraki UI. A site
 * repository adds its own with {@code javaboard.site.themes} in its custom/application.yml ("id|name", comma separated)
 * and their CSS under {@code [data-theme="id"]} in its custom.css (DEVELOPMENT.md "4"). The admin pages keep their
 * own layout and parts but take the theme's colours and corners (admin/layout, AdminThemeVariables). Templates read it as {@code ${@siteTheme.current()}}; kept in memory like the other page settings and
 * dropped as soon as the setting is saved.
 */
@Component("siteTheme")
public class SiteTheme implements SiteSettingDefinitions {

    public static final String KEY = "site.theme";
    public static final String DEFAULT = "javaboard";

    /** The themes in site.css (the default) and themes.css, in the order the settings screen shows them. */
    static final List<SiteSettingDefinition.Choice> BUILT_IN = List.of(
            new SiteSettingDefinition.Choice(DEFAULT, "기본 (javaboard)"),
            new SiteSettingDefinition.Choice("dark", "daisyUI 어두운 (dark)"),
            new SiteSettingDefinition.Choice("dim", "daisyUI 부드러운 어두운 (dim)"),
            new SiteSettingDefinition.Choice("corporate", "daisyUI 차분한 파랑 (corporate)"),
            new SiteSettingDefinition.Choice("nord", "daisyUI 북유럽 (nord)"),
            new SiteSettingDefinition.Choice("winter", "daisyUI 겨울 파랑 (winter)"),
            new SiteSettingDefinition.Choice("emerald", "daisyUI 초록 (emerald)"),
            new SiteSettingDefinition.Choice("cupcake", "daisyUI 파스텔 (cupcake)"),
            new SiteSettingDefinition.Choice("flowbite", "Flowbite 모양"),
            new SiteSettingDefinition.Choice("tailadmin", "TailAdmin 모양"),
            new SiteSettingDefinition.Choice("hyperui", "HyperUI 모양"),
            new SiteSettingDefinition.Choice("merakiui", "Meraki UI 모양"));

    private static final Pattern ID = Pattern.compile("[a-z0-9][a-z0-9-]{0,39}");

    private final List<SiteSettingDefinition.Choice> choices;
    private final String defaultTheme;
    private final CachedSetting<String> setting;

    /**
     * {@code javaboard.site.default-theme}: the theme a new site starts with (the setting's first value), for a site
     * repository whose own theme should be on from the first start; the setting decides after that.
     */
    public SiteTheme(SettingCache cache, @Value("${javaboard.site.themes:}") String siteThemes,
                     @Value("${javaboard.site.default-theme:" + DEFAULT + "}") String defaultTheme) {
        this.choices = withSiteThemes(siteThemes);
        var ids = choices.stream().map(SiteSettingDefinition.Choice::value).toList();
        this.defaultTheme = defaultTheme.strip();
        if (!ids.contains(this.defaultTheme)) {
            throw new IllegalStateException("javaboard.site.default-theme: '" + this.defaultTheme
                    + "' is not one of " + ids);
        }
        this.setting = cache.of(KEY,
                value -> Optional.of(value.strip().toLowerCase(Locale.ROOT)).filter(ids::contains), this.defaultTheme);
    }

    /**
     * The built-in themes followed by a site's own, given as {@code "id|name, id|name"}. An id is lower-case letters,
     * digits and hyphens (it becomes a CSS attribute value); a malformed entry is refused at start-up, so a typo in
     * custom/application.yml does not quietly drop a theme.
     */
    static List<SiteSettingDefinition.Choice> withSiteThemes(String siteThemes) {
        var all = new LinkedHashMap<String, SiteSettingDefinition.Choice>();
        BUILT_IN.forEach(choice -> all.put(choice.value(), choice));
        if (siteThemes != null && !siteThemes.isBlank()) {
            for (var entry : siteThemes.split(",")) {
                var parts = entry.split("\\|", 2);
                var id = parts[0].strip();
                if (!ID.matcher(id).matches()) {
                    throw new IllegalStateException("javaboard.site.themes: '" + id
                            + "' is not a theme id (lower-case letters, digits and hyphens)");
                }
                var name = parts.length > 1 && !parts[1].isBlank() ? parts[1].strip() : id;
                all.put(id, new SiteSettingDefinition.Choice(id, name + " (사이트 테마)"));
            }
        }
        return List.copyOf(new ArrayList<>(all.values()));
    }

    @Override
    public String settingGroup() {
        return SettingGroups.SITE;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(SiteSettingDefinition.choice(KEY, defaultTheme,
                "사이트 테마: 회원·방문자 화면의 색과 부품 모양 (배치는 그대로, 관리자 화면은 색·모서리만 따라 바뀜)", choices));
    }

    /** The theme id for {@code data-theme}; the default theme when missing or no longer offered. */
    @Transactional(readOnly = true)
    public String current() {
        return setting.get();
    }

    /**
     * Whether a page in this theme needs {@code /site-ui/themes.css} (fragments/site-style.html): the default theme is in
     * site.css and a site's own in its custom.css.
     */
    public boolean inThemesFile(String theme) {
        return !DEFAULT.equals(theme) && BUILT_IN.stream().anyMatch(choice -> choice.value().equals(theme));
    }

    /** The themes offered with their names, built-in first (also to members, for their 내 글 모음). */
    public List<SiteSettingDefinition.Choice> choices() {
        return choices;
    }

    /** The ids offered, built-in first (for tests and the settings screen). */
    public List<String> ids() {
        return choices.stream().map(SiteSettingDefinition.Choice::value).toList();
    }
}
