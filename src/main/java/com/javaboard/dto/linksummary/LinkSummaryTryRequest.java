package com.javaboard.dto.linksummary;

import java.util.Map;

/**
 * A link to have summarised once by every AI, to look at only.
 *
 * @param prompts each AI's prompt by its id as it stands on the screen, saved or not
 */
public record LinkSummaryTryRequest(String address, Map<String, String> prompts) {

    public LinkSummaryTryRequest {
        prompts = prompts == null ? Map.of() : prompts;
    }
}
