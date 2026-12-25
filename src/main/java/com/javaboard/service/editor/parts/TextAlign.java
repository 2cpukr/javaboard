package com.javaboard.service.editor.parts;

import com.javaboard.service.editor.DocumentCheck;
import com.javaboard.service.editor.DocumentPart;
import com.javaboard.service.editor.EditorFeature;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

import java.util.Optional;
import java.util.Set;

/**
 * Alignment of paragraphs, headings and images ({@code attrs.textAlign}): center, right or justify, written as a class
 * ({@code text-align-center}), never a style attribute, so the page keeps its Content-Security-Policy.
 */
@Component
@Order(40)
public class TextAlign implements DocumentPart {

    static final EditorFeature FEATURE = new EditorFeature("textAlign", "정렬", "문단과 사진을 가운데·오른쪽, 문단을 양쪽 맞춤",
            "class=\"text-align-center\" 등");
    private static final Set<String> VALUES = Set.of("center", "right", "justify");

    @Override
    public Optional<EditorFeature> feature() {
        return Optional.of(FEATURE);
    }

    /** Copies an allowed alignment into {@code out}. */
    static void copy(JsonNode attrs, ObjectNode out, DocumentCheck check) {
        var value = attrs == null ? null : attrs.get("textAlign");
        if (check.allows(FEATURE) && value != null && value.isString() && VALUES.contains(value.stringValue())) {
            out.put("textAlign", value.stringValue());
        }
    }

    /** The class of a kept alignment, or {@code null}. */
    static String className(JsonNode attrs) {
        var value = attrs == null ? null : attrs.get("textAlign");
        return value != null && value.isString() ? "text-align-" + value.stringValue() : null;
    }
}
