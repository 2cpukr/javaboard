package com.javaboard.service.editor.parts;

import com.javaboard.service.editor.DocumentCheck;
import com.javaboard.service.editor.Html;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

import java.util.Optional;
import java.util.regex.Pattern;

/** What the editor's videos share: only the video's id is kept, and a sandboxed frame plays it on its site's player ({@code SecurityConfig.VIDEO_FRAMES}). */
final class VideoFrame {

    private VideoFrame() {
    }

    /** The {@code videoId} alone, when it is text of this form; any other video is left out of the post. */
    static Optional<ObjectNode> attrs(JsonNode attrs, Pattern form, DocumentCheck check) {
        var id = attrs == null ? null : attrs.get("videoId");
        if (id == null || !id.isString() || !form.matcher(id.stringValue()).matches()) {
            return Optional.empty();
        }
        var out = check.newObject();
        out.put("videoId", id.stringValue());
        return Optional.of(out);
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
