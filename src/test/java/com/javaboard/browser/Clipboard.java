package com.javaboard.browser;

import com.microsoft.playwright.Locator;

import java.util.Base64;
import java.util.Map;

/** Pastes into a box of the page what another program copied. */
final class Clipboard {

    private Clipboard() {
    }

    static void paste(Locator box, String words) {
        paste(box, words, "", new byte[0]);
    }

    /** A screen capture, say. */
    static void paste(Locator box, byte[] picture) {
        paste(box, "", "", picture);
    }

    /** The copy in every form the program gives it in; an empty one is not there. */
    static void paste(Locator box, String words, String html, byte[] picture) {
        paste(box, words, html, "", picture);
    }

    /** As Word gives it: its pictures are in the RTF only. */
    static void paste(Locator box, String words, String html, String rtf, byte[] picture) {
        box.evaluate("""
                (box, { words, html, rtf, picture }) => {
                    const copied = new DataTransfer();
                    if (html) copied.setData("text/html", html);
                    if (rtf) copied.setData("text/rtf", rtf);
                    if (words) copied.setData("text/plain", words);
                    if (picture) {
                        const bytes = Uint8Array.from(atob(picture), (each) => each.charCodeAt(0));
                        copied.items.add(new File([bytes], "image.png", { type: "image/png" }));
                    }
                    box.dispatchEvent(new ClipboardEvent("paste", { clipboardData: copied, bubbles: true, cancelable: true }));
                }""", Map.of("words", words, "html", html, "rtf", rtf, "picture", Base64.getEncoder().encodeToString(picture)));
    }
}
