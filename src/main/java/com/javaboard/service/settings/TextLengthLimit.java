package com.javaboard.service.settings;

import java.util.List;
import java.util.Optional;

/**
 * How many characters a text a member writes may have (post, comment, message): one number site setting per kind,
 * checked by {@code @WithinContentLimit(limit = ...)} on the form and shown under the text box as "n / max자"
 * ({@code fragments/form :: charCount}, {@code site-ui/char-count.js}).
 * <p>
 * Characters are counted as people see them typed: a line break is one ({@link #count}, the browser sends {@code \r\n}),
 * and the count is the same as the page's ({@code String.length} here, {@code value.length} there; an emoji is two in
 * both). A new kind is a subclass bean.
 */
public abstract class TextLengthLimit implements SiteSettingDefinitions {

    private static final String CUT = "\n…(뒷부분 줄임)";

    private final String key;
    private final int defaultValue;
    private final int min;
    private final int max;
    private final String group;
    private final String description;
    private final CachedSetting<Integer> setting;

    protected TextLengthLimit(SettingCache settings, String key, int defaultValue, int min,
                              int max, String group, String description) {
        this.key = key;
        this.defaultValue = defaultValue;
        this.min = min;
        this.max = max;
        this.group = group;
        this.description = description;
        this.setting = settings.of(key,
                value -> Optional.of(SiteSettingDefinition.clampedNumber(value, min, max, defaultValue)), defaultValue);
    }

    /** The characters of {@code text} as the page counts them: each line break is one. */
    public static int count(String text) {
        return text == null ? 0 : text.replace("\r\n", "\n").length();
    }

    /** {@code 20,000} */
    public static String formatted(int number) {
        return String.format("%,d", number);
    }

    /** The message when the text has {@code length} characters, more than {@link #maxLength()}. */
    public abstract String tooLong(int length);

    @Override
    public String settingGroup() {
        return group;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return List.of(SiteSettingDefinition.number(key, defaultValue, min, max,
                description + " (" + min + "~" + max + ", 기본 " + defaultValue + ")",
                description + "는 " + min + "~" + max + " 사이의 정수로 입력하세요."));
    }

    /** The most characters the text may have. */
    public int maxLength() {
        return setting.get();
    }

    public boolean fits(String text) {
        return count(text) <= maxLength();
    }

    /**
     * {@code head} and {@code text} to put under what a member writes in answer to it. A long text is cut so that both
     * take at most four fifths of the limit and leave room for the answer.
     */
    public String quoted(String head, String text) {
        int room = Math.max(0, maxLength() * 4 / 5 - head.length());
        if (text.length() <= room) {
            return head + text;
        }
        int end = Math.max(0, room - CUT.length());
        if (end > 0 && Character.isHighSurrogate(text.charAt(end - 1))) {
            end--;
        }
        return head + text.substring(0, end) + CUT;
    }
}
