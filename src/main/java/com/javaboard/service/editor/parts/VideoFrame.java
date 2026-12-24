package com.javaboard.service.editor.parts;

import com.javaboard.service.editor.Html;

/** The sandboxed frame an editor video plays in, on the player of its site ({@code SecurityConfig.VIDEO_FRAMES}). */
final class VideoFrame {

    private VideoFrame() {
    }

    static void render(Html html, String cssClass, String player, String title, int width, int height) {
        html.open("div", "class", cssClass)
                .open("iframe", "src", player, "title", title, "width", String.valueOf(width),
                        "height", String.valueOf(height), "loading", "lazy",
                        "sandbox", "allow-scripts allow-same-origin allow-presentation allow-popups",
                        "allow", "accelerometer; encrypted-media; gyroscope; picture-in-picture; fullscreen",
                        "referrerpolicy", "strict-origin-when-cross-origin", "allowfullscreen", "")
                .close("iframe").close("div");
    }
}
