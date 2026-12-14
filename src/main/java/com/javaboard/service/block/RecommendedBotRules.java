package com.javaboard.service.block;

import java.util.List;

/**
 * Crawlers that read many pages but bring no visitors (AI training crawlers and SEO analysis tools). The bot block
 * screen offers them as a list the administrator may add to the rules; nothing is blocked until it is saved. Search
 * engines (Googlebot, bingbot, Yeti, Daumoa) are left out on purpose.
 */
public final class RecommendedBotRules {

    public static final List<String> RULES = List.of(
            "gptbot", "ccbot", "bytespider", "claudebot", "anthropic-ai", "meta-externalagent", "amazonbot",
            "imagesiftbot", "ahrefsbot", "semrushbot", "mj12bot", "dotbot", "petalbot", "blexbot",
            "dataforseobot", "serpstatbot", "barkrowler");

    private RecommendedBotRules() {
    }
}
