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
 * where it stands when it is narrower ({@link TextAlign}). What its writer says about it ({@code attrs.caption}) stands
 * below it. In a line with others ({@link ImageRow}) it is as wide as its shape asks for instead. The
 * address and size are the site's own ({@link RenderContext}): an image of another post or from elsewhere on the web
 * is never shown.
 */
@Component
@Order(60)
public class ImageNode implements DocumentNode {

    public static final String TYPE = "image";
    static final int MAX_ALT = 200;
    static final int MAX_CAPTION = 200;
    /** The narrowest and the widest shape a picture in a line is shown in, in tenths of its height (rich.css). */
    static final int NARROWEST = 3;
    static final int WIDEST = 30;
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
        copyLine("alt", MAX_ALT, attrs, out);
        copyLine("caption", MAX_CAPTION, attrs, out);
        var size = attrs.get("size");
        if (size != null && size.isInt() && isSize(size.asInt())) {
            out.put("size", size.asInt());
        }
        TextAlign.copy(attrs, out, check);
        return Optional.of(out);
    }

    /** Keeps a line of plain text, cut at {@code max} characters. */
    private static void copyLine(String name, int max, JsonNode attrs, ObjectNode out) {
        var value = attrs.get(name);
        if (value == null || !value.isString()) {
            return;
        }
        var text = value.stringValue().replaceAll("\\p{Cntrl}", " ").strip();
        if (!text.isEmpty()) {
            out.put(name, text.length() > max ? text.substring(0, max) : text);
        }
    }

    private static boolean isSize(int percent) {
        return percent >= SMALLEST_SIZE && percent <= LARGEST_SIZE && percent % SIZE_STEP == 0;
    }

    @Override
    public String plainText(JsonNode attrs) {
        var caption = attrs.path("caption").asString("");
        return caption.isEmpty() ? "[이미지]" : "[이미지] " + caption;
    }

    @Override
    public void render(JsonNode attrs, Html html, Runnable children, RenderContext context) {
        context.image(attrs.get("id").asLong()).ifPresent(image -> {
            var caption = attrs.path("caption").asString("");
            boolean alone = context.sideBySide() == 0;
            int size = alone ? attrs.path("size").asInt(0) : 0;
            var place = alone ? Stream.of(size > 0 ? "rich-size-" + size : null, TextAlign.className(attrs))
                    .filter(Objects::nonNull).toList() : List.of("rich-shape-" + shape(image));
            if (alone && caption.isEmpty()) {
                picture(attrs, html, context, image, place, size > 0 ? size : 100);
                return;
            }
            html.open("figure", "class", Stream.concat(Stream.of("rich-figure"), place.stream()).collect(Collectors.joining(" ")));
            picture(attrs, html, context, image, List.of(), size > 0 ? size : 100 / Math.max(context.sideBySide(), 1));
            if (!caption.isEmpty()) {
                html.open("figcaption").text(caption).close("figcaption");
            }
            html.close("figure");
        });
    }

    /** How wide a picture is for its height, in tenths. */
    private static int shape(RenderContext.ImageView image) {
        return Math.clamp(Math.round(10f * image.width() / Math.max(image.height(), 1)), NARROWEST, WIDEST);
    }

    /** @param share how much of the text's width it takes, in percent */
    private static void picture(JsonNode attrs, Html html, RenderContext context, RenderContext.ImageView image,
                                List<String> classes, int share) {
        var width = String.valueOf(image.width());
        var attributes = new ArrayList<>(List.of("src", image.url()));
        if (!classes.isEmpty()) {
            attributes.addAll(List.of("class", String.join(" ", classes)));
        }
        if (image.width() > AttachmentStore.SMALL_WIDTH) {
            // Small screens may take the small copy.
            attributes.addAll(List.of("srcset", image.url() + "?size=small " + AttachmentStore.SMALL_WIDTH + "w, "
                    + image.url() + " " + width + "w", "sizes", "(max-width: " + width + "px) " + share + "vw, " + width + "px"));
        }
        attributes.addAll(List.of("alt", attrs.path("alt").asString(""), "width", width,
                "height", String.valueOf(image.height())));
        // The first picture is usually the biggest thing at the top: fetched at once and first; the rest load as
        // they come into view.
        attributes.addAll(context.firstImage() ? List.of("fetchpriority", "high")
                : List.of("loading", "lazy", "decoding", "async"));
        html.open("img", attributes.toArray(String[]::new));
    }
}
