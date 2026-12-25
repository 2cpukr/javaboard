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
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * An image uploaded through the editor, kept only as its number ({@code attrs.id}), a short description, how much
 * of the text's width it takes ({@code attrs.size}, a class in the HTML; without it as wide as the text or itself) and
 * where it stands when it is narrower ({@link TextAlign}). The
 * address and size are the site's own ({@link RenderContext}): an image of another post or from elsewhere on the web
 * is never shown.
 */
@Component
@Order(60)
public class ImageNode implements DocumentNode {

    public static final String TYPE = "image";
    static final int MAX_ALT = 200;
    /** The sizes a picture can be given, in percent of the text's width: every five from the smallest (rich.css). */
    static final int SMALLEST_SIZE = 20;
    static final int LARGEST_SIZE = 95;
    static final int SIZE_STEP = 5;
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
        var size = attrs.get("size");
        if (size != null && size.isInt() && isSize(size.asInt())) {
            out.put("size", size.asInt());
        }
        TextAlign.copy(attrs, out, check);
        return Optional.of(out);
    }

    private static boolean isSize(int percent) {
        return percent >= SMALLEST_SIZE && percent <= LARGEST_SIZE && percent % SIZE_STEP == 0;
    }

    @Override
    public String plainText(JsonNode attrs) {
        return "[이미지]";
    }

    @Override
    public void render(JsonNode attrs, Html html, Runnable children, RenderContext context) {
        var alt = attrs.get("alt");
        int size = attrs.path("size").asInt(0);
        context.image(attrs.get("id").asLong()).ifPresent(image -> {
            var width = String.valueOf(image.width());
            var attributes = new ArrayList<>(List.of("src", image.url()));
            var classes = Stream.of(size > 0 ? "rich-size-" + size : null, TextAlign.className(attrs))
                    .filter(Objects::nonNull).collect(Collectors.joining(" "));
            if (!classes.isEmpty()) {
                attributes.addAll(List.of("class", classes));
            }
            if (image.width() > AttachmentStore.SMALL_WIDTH) {
                // Small screens may take the small copy.
                attributes.addAll(List.of("srcset", image.url() + "?size=small " + AttachmentStore.SMALL_WIDTH + "w, "
                        + image.url() + " " + width + "w", "sizes", "(max-width: " + width + "px) " + (size > 0 ? size : 100) + "vw, " + width + "px"));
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
