package com.javaboard.dto.adcheck;

import java.util.Map;

/**
 * A post's words to have every AI look at once, to look at only.
 *
 * @param prompts each AI's prompt by its id as it stands on the screen, saved or not
 */
public record AdCheckTryRequest(String title, String text, Map<String, String> prompts) {

    public AdCheckTryRequest {
        title = title == null ? "" : title.strip();
        text = text == null ? "" : text.strip();
        prompts = prompts == null ? Map.of() : prompts;
    }
}
