package com.javaboard.service.editor.parts;

import com.javaboard.service.attachment.AttachmentStore;
import com.javaboard.service.editor.DocumentCheck;
import com.javaboard.service.editor.DocumentNode;
import com.javaboard.service.editor.EditorFeature;
import com.javaboard.service.editor.Html;
import com.javaboard.service.editor.RenderContext;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * An image uploaded through the editor, kept only as its number ({@code attrs.id}) and a short description. The
 * address and size are the site's own ({@link RenderContext}): an image of another post or from elsewhere on the web
 * is never shown.
 */
@Component
@Order(60)
public class ImageNode implements DocumentNode {

    public static final String TYPE = "image";
    static final int MAX_ALT = 200;
    private static final EditorFeature FEATURE = new EditorFeature("image", "이미지",
            "이 사이트에 올린 이미지만(PNG·JPEG·GIF·WebP, 내용으로 확인, 크기는 게시판 설정), 다른 사이트 이미지 주소는 불가",
            "<img src=\"/editor-images/번호\">");

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public Optional<EditorFeature> feature() {
        return Optional.of(FEATURE);
    }

    @Override
    public Content content() {
        return Content.NONE;
    }

    @Override
    public Optional<ObjectNode> attrs(JsonNode attrs, DocumentCheck check) {
        var id = attrs == null ? null : attrs.get("id");
        long value = id == null ? 0 : id.isIntegralNumber() ? id.asLong()
                : id.isString() && id.stringValue().matches("\\d{1,18}") ? Long.parseLong(id.stringValue()) : 0;
        if (value <= 0) {
            return Optional.empty();
        }
        check.useImage(value);
        var out = check.newObject();
        out.put("id", value);
        var alt = attrs.get("alt");
        if (alt != null && alt.isString()) {
            var text = alt.stringValue().replaceAll("\\p{Cntrl}", " ").strip();
            if (!text.isEmpty()) {
                out.put("alt", text.length() > MAX_ALT ? text.substring(0, MAX_ALT) : text);
            }
        }
        return Optional.of(out);
    }

    @Override
    public String plainText(JsonNode attrs) {
        return "[이미지]";
    }

    @Override
    public void render(JsonNode attrs, Html html, Runnable children, RenderContext context) {
        var alt = attrs.get("alt");
        context.image(attrs.get("id").asLong()).ifPresent(image -> {
            var width = String.valueOf(image.width());
            var attributes = new ArrayList<>(List.of("src", image.url()));
            if (image.width() > AttachmentStore.SMALL_WIDTH) {
                // Small screens may take the small copy.
                attributes.addAll(List.of("srcset", image.url() + "?size=small " + AttachmentStore.SMALL_WIDTH + "w, "
                        + image.url() + " " + width + "w", "sizes", "(max-width: " + width + "px) 100vw, " + width + "px"));
            }
            attributes.addAll(List.of("alt", alt == null ? "" : alt.stringValue(), "width", width,
                    "height", String.valueOf(image.height())));
            // The first picture is usually the biggest thing at the top: fetched at once and first; the rest load as
            // they come into view.
            attributes.addAll(context.firstImage() ? List.of("fetchpriority", "high")
                    : List.of("loading", "lazy", "decoding", "async"));
            html.open("img", attributes.toArray(String[]::new));
        });
    }
}
