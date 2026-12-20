package com.javaboard.service.editor.parts;

import com.javaboard.service.editor.DocumentCheck;
import com.javaboard.service.editor.DocumentNode;
import com.javaboard.service.editor.EditorFeature;
import com.javaboard.service.editor.Html;
import com.javaboard.service.editor.RenderContext;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

import java.util.List;
import java.util.Optional;

/** A numbered list ({@code <ol>}), starting at 1 unless the member began elsewhere (1–99999). */
@Component
@Order(31)
public class OrderedList implements DocumentNode {

    private static final EditorFeature FEATURE = new EditorFeature("orderedList", "번호 목록", "1. 2. 3. 번호 목록",
            "<ol><li>");

    @Override
    public String type() {
        return "orderedList";
    }

    @Override
    public Optional<EditorFeature> feature() {
        return Optional.of(FEATURE);
    }

    @Override
    public Content content() {
        return Content.CHILDREN;
    }

    @Override
    public List<String> childTypes() {
        return List.of(ListItems.TYPE);
    }

    @Override
    public Optional<ObjectNode> attrs(JsonNode attrs, DocumentCheck check) {
        var out = check.newObject();
        var start = attrs == null ? null : attrs.get("start");
        if (start != null && start.isIntegralNumber() && start.asLong() > 1 && start.asLong() < 100_000) {
            out.put("start", start.asInt());
        }
        return Optional.of(out);
    }

    @Override
    public void render(JsonNode attrs, Html html, Runnable children, RenderContext context) {
        var start = attrs.get("start");
        html.open("ol", "start", start == null ? null : String.valueOf(start.asInt()));
        children.run();
        html.close("ol");
    }
}
