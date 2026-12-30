package com.javaboard.service.settings;

import com.javaboard.dto.settings.SiteSettingResponse;
import com.javaboard.dto.settings.SiteSettingRow;
import com.javaboard.dto.settings.SiteSettingRow.Card;
import com.javaboard.security.menu.AdminMenuRegistry;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.stream.Collectors;

/**
 * The settings of one group as the cards of the settings screen: those with the same title ({@link SettingNames}) together,
 * the titles as their first setting comes, then a card for each other screen where some are changed. In a card they stand as
 * administrators arranged them, those that only count while a switch is on right below it.
 */
@Component("settingRows")
public class SettingRows {

    private final SettingNames names;
    private final AdminMenuRegistry menus;

    public SettingRows(SettingNames names, AdminMenuRegistry menus) {
        this.names = names;
        this.menus = menus;
    }

    public List<Card> cards(List<SiteSettingResponse> settings) {
        var here = settings.stream().map(SiteSettingResponse::settingKey).collect(Collectors.toSet());
        var rows = new LinkedHashMap<String, SiteSettingRow>();
        for (var setting : settings) {
            rows.put(setting.settingKey(), row(setting, rows.size()));
        }
        var cards = new LinkedHashMap<String, Card>();
        var elsewhere = new LinkedHashMap<String, Card>();
        rows.forEach((key, row) -> {
            var name = names.of(key);
            var parent = name.map(SettingNames.Name::under).filter(here::contains);
            if (row.kind() == SiteSettingRow.Kind.ELSEWHERE) {
                var page = row.setting().page();
                elsewhere.computeIfAbsent(page, address -> new Card(screen(address), address, new ArrayList<>())).rows().add(row);
            } else if (parent.isPresent()) {
                rows.get(parent.get()).under().add(row);
            } else {
                var title = name.map(SettingNames.Name::title).orElse("");
                cards.computeIfAbsent(title, words -> new Card(words, null, new ArrayList<>())).rows().add(row);
            }
        });
        var all = new ArrayList<>(cards.values());
        all.addAll(elsewhere.values());
        return all;
    }

    private SiteSettingRow row(SiteSettingResponse setting, int place) {
        var name = names.of(setting.settingKey());
        var unit = name.filter(known -> !known.lines()).map(SettingNames.Name::unit).orElse("");
        // One that is changed on another screen is called by its description, which says what of that screen it is.
        var here = name.filter(known -> setting.page() == null || setting.page().startsWith("/admin/settings#"));
        return new SiteSettingRow(setting, here.map(SettingNames.Name::name).orElseGet(() -> firstWords(setting)), unit,
                SiteSettingRow.kindOf(setting, name.map(SettingNames.Name::lines).orElse(true)), place, new ArrayList<>());
    }

    /** What the description starts with, for a setting that has no short name. */
    private static String firstWords(SiteSettingResponse setting) {
        return setting.description() == null ? setting.settingKey() : setting.description().split("\\(|: |\\. ", 2)[0].strip();
    }

    private String screen(String page) {
        return menus.find(SettingScreenAccess.menuOf(page)).map(AdminMenuRegistry.Menu::label).orElse("다른 화면");
    }
}
