package com.javaboard.dto.linksummary;

import java.util.Map;

/**
 * A link to have summarised once by every AI, to look at only.
 *
 * @param prompts each AI's prompt by its id as it stands on the screen, saved or not
 * @param details the same for "한국어로 자세히 보기", asked only about a page in another language
 */
public record LinkSummaryTryRequest(String address, Map<String, String> prompts, Map<String, String> details) {

    public LinkSummaryTryRequest {
        prompts = prompts == null ? Map.of() : prompts;
        details = details == null ? Map.of() : details;
    }
}
