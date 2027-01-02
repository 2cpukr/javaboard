package com.javaboard.service.settings;

import com.javaboard.dto.settings.SiteSettingResponse;
import com.javaboard.dto.settings.SiteSettingRow;
import com.javaboard.dto.settings.SiteSettingRow.Card;
import com.javaboard.security.menu.AdminMenuRegistry;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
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
        var rows = new LinkedHashMap<String, SiteSettingRow>();
        var byKey = settings.stream().collect(Collectors.toMap(SiteSettingResponse::settingKey, Function.identity()));
        var ends = settings.stream().filter(SettingRows::changedHere).map(setting -> names.of(setting.settingKey())
                .map(SettingNames.Name::upTo).orElse(null)).filter(Objects::nonNull).collect(Collectors.toSet());
        for (var setting : settings) {
            if (!ends.contains(setting.settingKey())) {
                rows.put(setting.settingKey(), row(setting, rows.size(), byKey));
            }
        }
        var cards = new LinkedHashMap<String, Card>();
        var elsewhere = new LinkedHashMap<String, Card>();
        rows.forEach((key, row) -> {
            var name = names.of(key);
            var parent = name.map(SettingNames.Name::under).filter(rows::containsKey);
            if (row.kind() == SiteSettingRow.Kind.ELSEWHERE) {
                elsewhere.computeIfAbsent(SettingScreenAccess.menuOf(row.setting().page()),
                        menu -> new Card(screen(menu), row.setting().page(), new ArrayList<>(), null)).rows().add(row);
            } else if (parent.isPresent()) {
                rows.get(parent.get()).under().add(row);
            } else {
                var title = name.map(SettingNames.Name::title).orElse("");
                cards.computeIfAbsent(title, words -> new Card(words, null, new ArrayList<>(),
                        when(name.map(SettingNames.Name::titleWhen).orElse(null), byKey))).rows().add(row);
            }
        });
        var all = new ArrayList<>(cards.values());
        elsewhere.values().stream().map(SettingRows::toTheWholeScreen).forEach(all::add);
        return all;
    }

    private SiteSettingRow row(SiteSettingResponse setting, int place, Map<String, SiteSettingResponse> all) {
        var name = names.of(setting.settingKey());
        var unit = name.filter(known -> !known.lines()).map(SettingNames.Name::unit).orElse("");
        // One that is changed on another screen is called by its description, which says what of that screen it is.
        var here = name.filter(known -> setting.page() == null || setting.page().startsWith("/admin/settings#"));
        var upTo = here.map(SettingNames.Name::upTo).map(all::get).map(end -> row(end, place, all)).orElse(null);
        return new SiteSettingRow(setting, here.map(SettingNames.Name::name).orElseGet(() -> firstWords(setting)), unit,
                SiteSettingRow.kindOf(setting, name.map(SettingNames.Name::lines).orElse(true)),
                name.map(SettingNames.Name::fewestLines).orElse(2), place, new ArrayList<>(),
                upTo, when(here.map(SettingNames.Name::when).orElse(null), all));
    }

    private static boolean changedHere(SiteSettingResponse setting) {
        return setting.page() == null;
    }

    /** The condition as it stands now; none when the setting it is about is not on the screen. */
    private static SiteSettingRow.When when(SettingNames.When when, Map<String, SiteSettingResponse> all) {
        return when == null || !all.containsKey(when.key()) ? null
                : new SiteSettingRow.When(when.key(), when.value(), when.value().equals(all.get(when.key()).settingValue()));
    }

    /** What the description starts with, for a setting that has no short name. */
    private static String firstWords(SiteSettingResponse setting) {
        return setting.description() == null ? setting.settingKey() : setting.description().split("\\(|: |\\. ", 2)[0].strip();
    }

    /** The link of settings in several places of their screen goes to the screen, not to the place of the first. */
    private static Card toTheWholeScreen(Card card) {
        boolean onePlace = card.rows().stream().map(row -> row.setting().page()).distinct().count() == 1;
        return onePlace ? card : new Card(card.title(), card.page().split("#", 2)[0], card.rows(), null);
    }

    private String screen(String menu) {
        return menus.find(menu).map(AdminMenuRegistry.Menu::label).orElse("다른 화면");
    }
}
