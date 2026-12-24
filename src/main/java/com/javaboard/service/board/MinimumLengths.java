package com.javaboard.service.board;

import com.javaboard.dto.common.HiddenCharacters;
import com.javaboard.service.settings.CachedSetting;
import com.javaboard.service.settings.NumberSetting;
import com.javaboard.service.settings.SettingCache;
import com.javaboard.service.settings.SettingGroups;
import com.javaboard.service.settings.SiteSettingDefinition;
import com.javaboard.service.settings.SiteSettingDefinitions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * How few characters a post's title, its text and a comment may have (user decision 2026-12-20, default
 * {@value #DEFAULT} each, 0: no minimum), counting only what shows: spaces, line breaks and invisible characters
 * ({@link HiddenCharacters}) do not count; an emoji is one. Checked by {@link LongEnough} on the post and comment forms
 * (web and app, the web editor's text, the one-line board's line as a title). Text that shows nothing at all is
 * refused as empty first ({@code @VisibleText}). Forms tell it beforehand: usable in templates as
 * {@code @minimumLengths} ({@code fragments/form :: minLength}, site-ui/form-errors.js).
 */
@Component
public class MinimumLengths implements SiteSettingDefinitions {

    public static final int DEFAULT = 5;
    public static final int MAX = 100;

    /** What the minimum is for. */
    public enum Kind {
        TITLE("article.min_title_length", "게시글 제목 최소 글자 수", "제목은 %d자 이상 입력하세요."),
        CONTENT("article.min_content_length", "게시글 본문 최소 글자 수", "내용은 %d자 이상 입력하세요."),
        COMMENT("comment.min_length", "댓글 최소 글자 수", "댓글은 %d자 이상 입력하세요.");

        private final String key;
        private final String label;
        private final String message;

        Kind(String key, String label, String message) {
            this.key = key;
            this.label = label;
            this.message = message;
        }

        public String key() {
            return key;
        }
    }

    private final int fallback;
    private final Map<Kind, CachedSetting<Integer>> settings = new EnumMap<>(Kind.class);

    /**
     * @param onByDefault whether a new database starts with {@value #DEFAULT} (true) or no minimum; tests start without
     *                    one so their short sample texts are taken, and {@code MinimumLengthTest} sets them
     */
    public MinimumLengths(SettingCache cache,
                          @Value("${javaboard.board.minimum-lengths-on-by-default:true}") boolean onByDefault) {
        this.fallback = onByDefault ? DEFAULT : 0;
        for (var kind : Kind.values()) {
            settings.put(kind, cache.number(setting(kind)));
        }
    }

    private NumberSetting setting(Kind kind) {
        return new NumberSetting(kind.key, fallback, 0, MAX);
    }

    /** The characters of {@code text} that show (not spaces, line breaks or invisible characters). */
    public static int visibleCount(String text) {
        return text == null ? 0
                : (int) text.codePoints().filter(codePoint -> codePoint != ' ' && !HiddenCharacters.hidden(codePoint)).count();
    }

    /** The fewest characters for the kind; 0 when there is no minimum. */
    public int of(Kind kind) {
        return settings.get(kind).get();
    }

    /** The message when the text is shorter than {@link #of}. */
    public String tooShort(Kind kind) {
        return kind.message.formatted(of(kind));
    }

    @Override
    public String settingGroup() {
        return SettingGroups.BOARD;
    }

    @Override
    public List<SiteSettingDefinition> siteSettings() {
        return java.util.Arrays.stream(Kind.values())
                .map(kind -> setting(kind).definition(
                        kind.label + " (0~" + MAX + ", 기본 " + DEFAULT + ", 0이면 제한 없음). 공백·줄바꿈·보이지 않는 글자는 세지 않음",
                        kind.label + "는 0~" + MAX + " 사이의 정수로 입력하세요."))
                .toList();
    }
}
