package com.javaboard.service.common;

import com.javaboard.exception.BusinessException;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Map;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;

/** Fills placeholders such as {@code {아이디}} in a text an administrator wrote (mail and notice templates). */
public final class Placeholders {

    private static final Pattern WORD = Pattern.compile("\\{[^{}\n]+}");

    private Placeholders() {
    }

    /**
     * {@code text}, refused with 400 on {@code field} when it has a word in braces that is none of {@code usable}: it
     * would reach the reader as typed.
     */
    public static String requireKnown(String field, String text, List<String> usable) {
        var unknown = WORD.matcher(text).results().map(MatchResult::group).filter(word -> !usable.contains(word)).distinct()
                .toList();
        if (!unknown.isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, field, "쓸 수 없는 말이 있습니다: " + String.join(" ", unknown)
                    + ". 넣을 수 있는 말: " + String.join(" ", usable));
        }
        return text;
    }

    /**
     * {@code template} with each placeholder (a key of {@code values}) replaced by its value, left to right in one
     * pass, so nothing in a value is taken for a placeholder.
     */
    public static String fill(String template, Map<String, String> values) {
        var text = new StringBuilder();
        int at = 0;
        while (at < template.length()) {
            int found = -1;
            String placeholder = null;
            for (var candidate : values.keySet()) {
                int index = template.indexOf(candidate, at);
                if (index >= 0 && (found < 0 || index < found)) {
                    found = index;
                    placeholder = candidate;
                }
            }
            if (placeholder == null) {
                break;
            }
            text.append(template, at, found).append(values.get(placeholder));
            at = found + placeholder.length();
        }
        return text.append(template, at, template.length()).toString();
    }
}
