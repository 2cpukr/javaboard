package com.javaboard.dto.analytics;

/**
 * Which User-Agents the statistics list.
 *
 * @param text what they contain, ignoring case; {@code ""} for any
 * @param old  only of systems and browsers nobody uses any more ({@code OldBrowser})
 */
public record AgentFilter(String text, boolean old) {

    public static final AgentFilter ALL = new AgentFilter("", false);
    static final int MAX_TEXT = 100;

    public AgentFilter {
        text = text == null ? "" : text.strip();
        text = text.substring(0, Math.min(MAX_TEXT, text.length()));
    }

    public boolean isAll() {
        return text.isEmpty() && !old;
    }
}
