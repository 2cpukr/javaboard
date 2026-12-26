package com.javaboard.dto.attachment;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Locale;

/**
 * What the download history is narrowed to: one board ({@code board}, null for all) and a value looked for in one
 * {@link Field}; no value, every row, or only those from the IP address of the row {@code same} (a link that does not name
 * the address).
 */
public record DownloadLogFilter(Long board, Field field, String value, Long same) {

    /** What a search looks in: words of the file name, a whole nickname or username, or an IP address or browser. */
    public enum Field {
        FILE("파일 이름"), MEMBER("받은 사람(닉네임·아이디)"), ORIGIN("IP·브라우저");

        private final String label;

        Field(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }

        public String param() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** Longest value kept; the rest is cut off. */
    public static final int MAX_LENGTH = 100;

    public DownloadLogFilter {
        value = value == null ? "" : value.strip();
        if (value.length() > MAX_LENGTH) {
            value = value.substring(0, MAX_LENGTH);
        }
        if (!value.isEmpty()) {
            same = null;
        }
    }

    /** From request parameters; an unknown field is the file name. */
    public static DownloadLogFilter of(Long board, String field, String value, Long same) {
        return new DownloadLogFilter(board, Arrays.stream(Field.values()).filter(each -> each.param().equals(field))
                .findFirst().orElse(Field.FILE), value, same);
    }

    public boolean isEmpty() {
        return board == null && value.isEmpty() && same == null;
    }

    /** The screen's address keeping this filter, for the page links. */
    public String link(String path) {
        var parts = new ArrayList<String>();
        if (board != null) {
            parts.add("board=" + board);
        }
        if (!value.isEmpty()) {
            parts.add("field=" + field.param() + "&value=" + URLEncoder.encode(value, StandardCharsets.UTF_8));
        }
        if (same != null) {
            parts.add("same=" + same);
        }
        return parts.isEmpty() ? path : path + "?" + String.join("&", parts);
    }
}
