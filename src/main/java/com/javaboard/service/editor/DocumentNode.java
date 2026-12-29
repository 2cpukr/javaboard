package com.javaboard.service.editor;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

import java.util.List;
import java.util.Optional;

/**
 * A node of the editor's document (Tiptap JSON {@code {"type": ..., "attrs": ..., "content": [...]}}). The server keeps
 * only known nodes with checked attributes ({@link #attrs}) and writes their HTML itself ({@link #render}); the
 * browser's HTML is never used.
 */
public interface DocumentNode extends DocumentPart {

    /** What a node may contain. */
    enum Content {
        /** Blocks (inline nodes among them are put into paragraphs). */
        BLOCKS,
        /** Text and line breaks (blocks among them give up their text). */
        INLINE,
        /** Only the node types of {@link #childTypes()} (anything else is put into a node of the first one). */
        CHILDREN,
        /** Nothing: a leaf. */
        NONE
    }

    String type();

    Content content();

    /** For {@link Content#CHILDREN}: the node types it holds, the first being the one other content is put into. */
    default List<String> childTypes() {
        return List.of();
    }

    /** For {@link Content#CHILDREN}: how many it keeps (more are left out). */
    default int maxChildren() {
        return Integer.MAX_VALUE;
    }

    /** Its checked children as it keeps them together (a table's rows with their merged cells). */
    default List<ObjectNode> arranged(List<ObjectNode> children) {
        return children;
    }

    /** Whether it stays with nothing in it, for its parent to decide ({@link #arranged}). */
    default boolean keptEmpty() {
        return false;
    }

    /** False for a node that only makes sense inside its parent (a list item, a table row or cell): found elsewhere it
     *  gives up its content. */
    default boolean standalone() {
        return true;
    }

    /** Text and line breaks sit inside paragraphs; everything else is a block. */
    default boolean inline() {
        return false;
    }

    /** Whether text inside it keeps its marks (code blocks drop them). */
    default boolean keepsMarks() {
        return true;
    }

    /**
     * The attributes kept, checked and rewritten from what the browser sent ({@code attrs} may be missing or of any
     * shape); empty when the node cannot be kept at all (an image of another post, a wrong video id).
     */
    default Optional<ObjectNode> attrs(JsonNode attrs, DocumentCheck check) {
        return Optional.of(check.newObject());
    }

    /** What the node stands for in the post's plain text (search, summaries), for leaves; blocks end with a line. */
    default String plainText(JsonNode attrs) {
        return "";
    }

    /** What its children are drawn with, {@code children} of them. */
    default RenderContext inside(RenderContext context, int children) {
        return context;
    }

    /** Writes the node's HTML; {@code children} writes its content in place. */
    void render(JsonNode attrs, Html html, Runnable children, RenderContext context);
}
