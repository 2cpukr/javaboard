package com.javaboard.browser;

import com.google.gson.JsonObject;
import com.microsoft.playwright.CDPSession;
import com.microsoft.playwright.Page;

/** A keyboard that puts a syllable together before it is in the text, as for Korean (Chrome's input method calls). */
final class ComposingKeyboard {

    private final CDPSession session;

    ComposingKeyboard(Page page) {
        session = page.context().newCDPSession(page);
    }

    /** What the syllable looks like so far, e.g. "ㄱ", "그", "글". */
    void compose(String soFar) {
        var typed = text(soFar);
        typed.addProperty("selectionStart", soFar.length());
        typed.addProperty("selectionEnd", soFar.length());
        session.send("Input.imeSetComposition", typed);
    }

    /** Puts the text in, in the place of the syllable that was put together until now. */
    void put(String text) {
        session.send("Input.insertText", text(text));
    }

    /** Types the syllable step by step, the last step being the whole syllable. */
    void type(String... steps) {
        for (var step : steps) {
            compose(step);
        }
        put(steps[steps.length - 1]);
    }

    private static JsonObject text(String text) {
        var typed = new JsonObject();
        typed.addProperty("text", text);
        return typed;
    }
}
