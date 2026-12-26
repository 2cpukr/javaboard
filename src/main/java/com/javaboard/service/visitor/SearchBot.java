package com.javaboard.service.visitor;

import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Robots known by name, for counting them ({@link VisitorAgent#isRobot}); told from the User-Agent, so a robot that
 * pretends to be another counts as that one.
 */
public enum SearchBot {
    GOOGLE("구글봇", "googlebot|googleother|google-inspectiontool"),
    NAVER("네이버봇", "yeti/|naverbot"),
    BING("빙봇", "bingbot|bingpreview"),
    DAUM("다음봇", "daumoa|\\bdaum/"),
    APPLE("애플봇", "applebot"),
    OPENAI("챗GPT봇", "gptbot|oai-searchbot|chatgpt-user"),
    CLAUDE("클로드봇", "claudebot|claude-user|claude-searchbot"),
    PERPLEXITY("퍼플렉시티봇", "perplexity"),
    OTHER("그 밖의 봇", "$^");

    private static final Set<SearchBot> SEARCH_ENGINES = EnumSet.of(GOOGLE, NAVER, BING, DAUM);

    private final String label;
    private final Pattern agent;

    SearchBot(String label, String agent) {
        this.label = label;
        this.agent = Pattern.compile(agent);
    }

    public static SearchBot of(String userAgent) {
        var lower = userAgent == null ? "" : userAgent.toLowerCase(Locale.ROOT);
        for (var bot : values()) {
            if (bot.agent.matcher(lower).find()) {
                return bot;
            }
        }
        return OTHER;
    }

    /** Whether {@code label} is that of a robot that brings visitors from a search engine. */
    public static boolean isSearchEngine(String label) {
        return SEARCH_ENGINES.stream().anyMatch(bot -> bot.label.equals(label));
    }

    public String label() {
        return label;
    }
}
