package com.javaboard.service.editor.parts;

import com.javaboard.service.editor.DocumentNode;
import com.javaboard.service.editor.EditorFeature;
import com.javaboard.service.editor.Html;
import com.javaboard.service.editor.RenderContext;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

import java.util.List;
import java.util.Optional;

/**
 * Two or three images side by side ({@link ImageNode}), all as high: each takes the width its shape asks for. It goes
 * with the image feature, as it holds nothing else.
 */
@Component
@Order(61)
public class ImageRow implements DocumentNode {

    static final int MOST = 3;

    @Override
    public String type() {
        return "imageRow";
    }

    @Override
    public Optional<EditorFeature> feature() {
        return Optional.empty();
    }

    @Override
    public Content content() {
        return Content.CHILDREN;
    }

    @Override
    public List<String> childTypes() {
        return List.of(ImageNode.TYPE);
    }

    @Override
    public int maxChildren() {
        return MOST;
    }

    @Override
    public RenderContext inside(RenderContext context, int children) {
        return context.sideBySide(children);
    }

    @Override
    public void render(JsonNode attrs, Html html, Runnable children, RenderContext context) {
        html.open("div", "class", "rich-row");
        children.run();
        html.close("div");
    }
}
