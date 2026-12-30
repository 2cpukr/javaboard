package com.javaboard.dto.settings;

import com.javaboard.service.settings.SiteSettingDefinition;

import java.util.List;
import java.util.stream.Stream;

/**
 * A setting as the settings screen shows it: its name on the left, and on the right what its value is changed with.
 *
 * @param unit  what its number counts, or empty
 * @param under the settings that count only while this switch is on
 * @param place its place in the group as administrators arranged it
 */
public record SiteSettingRow(SiteSettingResponse setting, String name, String unit, Kind kind, int place,
                             List<SiteSettingRow> under) {

    /** Settings under one title. {@code page} is the screen where they are changed, or {@code null}: here. */
    public record Card(String title, String page, List<SiteSettingRow> rows) {
    }

    public enum Kind { SWITCH, CHOICE, SELECT, NUMBER, LIMITS, LINES, TEXT, NAME, SECRET, PICTURE, ELSEWHERE }

    /** The value type of a nickname, which goes in a box of its own ({@code fragments/name-box}). */
    public static final String NICKNAME = "NICKNAME";

    /** The longest words of a few choices that still stand side by side. */
    private static final int SIDE_BY_SIDE = 22;
    private static final int SHOWN = 200;

    static boolean fewAndShort(List<SiteSettingDefinition.Choice> choices) {
        return choices.size() <= 3 && choices.stream().mapToInt(choice -> choice.label().length()).sum() <= SIDE_BY_SIDE;
    }

    /** What a setting is changed with by its type alone. */
    public static Kind kindOf(SiteSettingResponse setting, boolean lines) {
        if (setting.page() != null) {
            return setting.page().startsWith("/admin/settings#") ? Kind.PICTURE : Kind.ELSEWHERE;
        }
        if (!setting.choices().isEmpty()) {
            return fewAndShort(setting.choices()) ? Kind.CHOICE : Kind.SELECT;
        }
        return switch (setting.valueType()) {
            case "BOOLEAN" -> Kind.SWITCH;
            case "NUMBER", "DECIMAL" -> Kind.NUMBER;
            case NICKNAME -> Kind.NAME;
            case "REQUEST_LIMITS" -> Kind.LIMITS;
            case SiteSettingDefinition.SECRET -> Kind.SECRET;
            default -> lines || setting.settingValue() != null && setting.settingValue().contains("\n") ? Kind.LINES : Kind.TEXT;
        };
    }

    public String key() {
        return setting.settingKey();
    }

    public String value() {
        return setting.settingValue() == null ? "" : setting.settingValue();
    }

    public boolean on() {
        return "true".equalsIgnoreCase(value().strip());
    }

    /** What there is to pick, with the stored value too when it is no longer one of them. */
    public List<SiteSettingDefinition.Choice> options() {
        return setting.choices().stream().anyMatch(this::chosen) ? setting.choices()
                : Stream.concat(Stream.of(new SiteSettingDefinition.Choice(value(), value())), setting.choices().stream()).toList();
    }

    public boolean chosen(SiteSettingDefinition.Choice choice) {
        return choice.value().equalsIgnoreCase(value().strip());
    }

    /** The value in words, for one that is not changed here. */
    public String shown() {
        if (SiteSettingDefinition.SECRET.equals(setting.valueType())) {
            return value().isEmpty() ? "" : "저장됨";
        }
        if ("BOOLEAN".equals(setting.valueType())) {
            return on() ? "켬" : "끔";
        }
        var words = setting.choices().stream().filter(this::chosen).map(SiteSettingDefinition.Choice::label).findFirst().orElse(value());
        return words.length() > SHOWN ? words.substring(0, SHOWN) + "…" : words;
    }

    /** How many lines the box of a {@link Kind#LINES} setting starts with. */
    public int lines() {
        return (int) Math.clamp(value().lines().count() + 1, 2, 10);
    }
}
