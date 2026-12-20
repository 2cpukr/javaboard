package com.javaboard.service.editor.parts;

import com.javaboard.service.editor.DocumentNode;
import com.javaboard.service.editor.EditorFeature;
import com.javaboard.service.editor.Html;
import com.javaboard.service.editor.RenderContext;
import tools.jackson.databind.JsonNode;

import java.util.List;
import java.util.Optional;

/** A node without attributes written as one tag around its content ({@code <blockquote>}, {@code <li>}, {@code <hr>}). */
public class SimpleNode implements DocumentNode {

    private final String type;
    private final EditorFeature feature;
    private final Content content;
    private final String tag;
    private final List<String> childTypes;
    private final int maxChildren;
    private final boolean standalone;

    public SimpleNode(String type, EditorFeature feature, Content content, String tag) {
        this(type, feature, content, tag, List.of(), Integer.MAX_VALUE, true);
    }

    private SimpleNode(String type, EditorFeature feature, Content content, String tag, List<String> childTypes,
                       int maxChildren, boolean standalone) {
        this.type = type;
        this.feature = feature;
        this.content = content;
        this.tag = tag;
        this.childTypes = childTypes;
        this.maxChildren = maxChildren;
        this.standalone = standalone;
    }

    /** A node holding only {@code childTypes} (at most {@code maxChildren}), e.g. a list of list items. */
    public SimpleNode(String type, EditorFeature feature, String tag, int maxChildren, String... childTypes) {
        this(type, feature, Content.CHILDREN, tag, List.of(childTypes), maxChildren, true);
    }

    /** A part of another node (a list item, a table cell): always kept inside it, never on its own. */
    public static SimpleNode part(String type, Content content, String tag, String... childTypes) {
        return new SimpleNode(type, null, content, tag, List.of(childTypes), Integer.MAX_VALUE, false);
    }

    /** As {@link #part}, holding at most {@code maxChildren} of {@code childTypes}. */
    public static SimpleNode part(String type, String tag, int maxChildren, String... childTypes) {
        return new SimpleNode(type, null, Content.CHILDREN, tag, List.of(childTypes), maxChildren, false);
    }

    @Override
    public List<String> childTypes() {
        return childTypes;
    }

    @Override
    public int maxChildren() {
        return maxChildren;
    }

    @Override
    public boolean standalone() {
        return standalone;
    }

    @Override
    public String type() {
        return type;
    }

    @Override
    public Optional<EditorFeature> feature() {
        return Optional.ofNullable(feature);
    }

    @Override
    public Content content() {
        return content;
    }

    @Override
    public void render(JsonNode attrs, Html html, Runnable children, RenderContext context) {
        html.open(tag);
        if (content != Content.NONE) {
            children.run();
            html.close(tag);
        }
    }
}
