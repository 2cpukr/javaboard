package com.javaboard.service.editor;

import com.javaboard.dto.common.CoreAddress;
import com.javaboard.dto.common.MisleadingText;
import com.javaboard.exception.BusinessException;
import com.javaboard.service.board.ArticleContentLimit;
import com.javaboard.service.editor.DocumentNode.Content;
import com.javaboard.service.editor.parts.BasicParts;
import com.javaboard.service.editor.parts.ImageNode;
import com.javaboard.service.editor.parts.Paragraph;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * The web editor's documents (Tiptap JSON). {@link #check} takes what the browser sent and keeps only the parts the
 * site knows and administrators allow now, with checked attributes, as a new document; {@link #render} writes the
 * HTML of a stored document, checked again against the features allowed at that moment, so a feature switched off
 * disappears from old posts too. The HTML is always written by the site ({@link Html}); nothing from the browser is
 * ever passed through as markup.
 */
@Service
public class RichDocuments {

    /** The ceiling for any document; posts are held to the site's own limit first (ArticleContentLimit). */
    public static final int MAX_JSON = ArticleContentLimit.MAX * ArticleContentLimit.DOCUMENT_FACTOR;
    static final int MAX_NODES = 5_000;
    static final int MAX_DEPTH = 20;
    static final int MAX_IMAGES = 50;
    /**
     * Spaces and tabs before a line end. Tried only where they start and never given back, so a long run of them costs
     * no more than its length.
     */
    private static final Pattern BLANKS_AT_LINE_END = Pattern.compile("(?<![ \\t])[ \\t]++\\n");
    private static final String DOC = "doc";
    private static final String TEXT = "text";
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final JsonNodeFactory NODES = JsonNodeFactory.instance;

    /** A checked document: its JSON as stored, its plain text and the editor images it shows. */
    public record Checked(String json, String text, Set<Long> images) {
    }

    private final DocumentSchema schema;
    private final EditorFeatures features;

    public RichDocuments(DocumentSchema schema, EditorFeatures features) {
        this.schema = schema;
        this.features = features;
    }

    /** Keeps what is allowed of a document the browser sent; refused (409 on {@code content}) when unreadable or too big. */
    public Checked check(String json) {
        return check(json, feature -> true);
    }

    /** {@link #check(String)} with only these ({@code tools}) of the features allowed now. */
    public Checked check(String json, Predicate<String> tools) {
        if (json == null || json.isBlank()) {
            throw refused("본문을 입력하세요.");
        }
        if (json.length() > MAX_JSON) {
            throw refused("본문이 너무 깁니다. 내용을 줄이거나 나누어 올려 주세요.");
        }
        var check = new DocumentCheck(allowed(tools));
        var doc = normalize(read(json), check);
        stripAddresses(doc);
        return new Checked(JSON.writeValueAsString(doc), plainText(doc), Set.copyOf(check.images()));
    }

    private Set<String> allowed(Predicate<String> tools) {
        return features.allowed().stream().filter(tools).collect(Collectors.toSet());
    }

    /** The addresses behind a stored document's links, which its text does not show. */
    public static Set<String> addresses(String json) {
        var found = new LinkedHashSet<String>();
        addresses(read(json), found);
        return found;
    }

    private static void addresses(JsonNode node, Set<String> found) {
        if (node.get("marks") instanceof ArrayNode marks) {
            marks.forEach(mark -> {
                if (mark.get("attrs") instanceof ObjectNode attrs && string(attrs.get("href")) != null) {
                    found.add(string(attrs.get("href")));
                }
            });
        }
        children(node).forEach(child -> addresses(child, found));
    }

    /** Its links and the addresses written in it, as the site stores them ({@link CoreAddress}); code stays as written. */
    private static void stripAddresses(JsonNode node) {
        if (BasicParts.CODE_BLOCK.equals(string(node.get("type")))) {
            return;
        }
        if (node instanceof ObjectNode written && string(node.get(TEXT)) != null) {
            written.put(TEXT, CoreAddress.in(string(node.get(TEXT))));
        }
        if (node.get("marks") instanceof ArrayNode marks) {
            marks.forEach(mark -> {
                if (mark.get("attrs") instanceof ObjectNode attrs && string(attrs.get("href")) != null) {
                    attrs.put("href", CoreAddress.of(string(attrs.get("href"))));
                }
            });
        }
        children(node).forEach(RichDocuments::stripAddresses);
    }

    /** The images a stored document shows (to tie them to the post). */
    public Set<Long> images(String json) {
        var check = new DocumentCheck(features.allowed());
        normalize(read(json), check);
        return Set.copyOf(check.images());
    }

    /** The plain text of a stored document without its block quotes; empty when it cannot be read. */
    public String textOutsideQuotes(String json) {
        try {
            var doc = (ObjectNode) read(json);
            doc.set("content", array(children(doc).stream().filter(node -> !BasicParts.BLOCKQUOTE.equals(string(node.get("type")))).toList()));
            return plainText(normalize(doc, new DocumentCheck(features.allowed())));
        } catch (BusinessException e) {
            return "";
        }
    }

    /**
     * The HTML of a stored document, with only what is allowed now; empty when it cannot be read. Blank lines show as
     * they were written, except the ones before and after everything (the editor always keeps one at the end).
     */
    public String render(String json, RenderContext context) {
        return render(json, context, feature -> true);
    }

    /** {@link #render(String, RenderContext)} with only these ({@code tools}) of the features allowed now. */
    public String render(String json, RenderContext context, Predicate<String> tools) {
        try {
            var doc = normalize(read(json), new DocumentCheck(allowed(tools)));
            var html = new Html();
            BlankLines.withoutOuter(children(doc)).forEach(node -> render(node, html, context));
            return html.toString();
        } catch (BusinessException e) {
            return "";
        }
    }

    /** A stored document with its images renumbered ({@code ids}: old number to new), for a copied post. */
    public static String renumberImages(String json, Map<Long, Long> ids) {
        var doc = read(json);
        renumber(doc, ids);
        return JSON.writeValueAsString(doc);
    }

    private static void renumber(JsonNode node, Map<Long, Long> ids) {
        var attrs = node.get("attrs");
        if (ImageNode.TYPE.equals(string(node.get("type"))) && attrs instanceof ObjectNode image && attrs.has("id")
                && ids.containsKey(attrs.get("id").asLong())) {
            image.put("id", ids.get(attrs.get("id").asLong()));
        }
        children(node).forEach(child -> renumber(child, ids));
    }

    /** A document holding plain text, one paragraph per line (to edit a text post in the editor). */
    public static String fromText(String text) {
        var content = NODES.arrayNode();
        for (var line : (text == null ? "" : text).split("\n", -1)) {
            var paragraph = NODES.objectNode().put("type", Paragraph.TYPE);
            if (!line.isEmpty()) {
                paragraph.set("content", NODES.arrayNode().add(NODES.objectNode().put("type", TEXT).put(TEXT, line)));
            }
            content.add(paragraph);
        }
        return JSON.writeValueAsString(NODES.objectNode().put("type", DOC).set("content", content));
    }

    static BusinessException refused(String message) {
        return new BusinessException(HttpStatus.CONFLICT, "content", message);
    }

    private static JsonNode read(String json) {
        try {
            var tree = JSON.readTree(json == null ? "" : json);
            if (tree == null || !tree.isObject() || !DOC.equals(string(tree.get("type")))) {
                throw refused("본문을 읽을 수 없습니다. 다시 시도해 주세요.");
            }
            return tree;
        } catch (JacksonException e) {
            throw refused("본문을 읽을 수 없습니다. 다시 시도해 주세요.");
        }
    }

    private ObjectNode normalize(JsonNode root, DocumentCheck check) {
        var doc = NODES.objectNode().put("type", DOC);
        doc.set("content", array(blocks(children(root.get("content"), check, 1, true))));
        return doc;
    }

    private List<ObjectNode> children(JsonNode content, DocumentCheck check, int depth, boolean keepMarks) {
        var kept = new ArrayList<ObjectNode>();
        if (content != null && content.isArray()) {
            for (var child : content) {
                kept.addAll(node(child, check, depth, keepMarks));
            }
        }
        return kept;
    }

    /** A node as kept: itself, its content alone (a part that is unknown or not allowed) or nothing. */
    private List<ObjectNode> node(JsonNode node, DocumentCheck check, int depth, boolean keepMarks) {
        if (node == null || !node.isObject()) {
            return List.of();
        }
        if (depth > MAX_DEPTH || !check.countNode()) {
            throw refused("본문의 구성이 너무 복잡합니다. 목록·인용을 줄여 주세요.");
        }
        var type = string(node.get("type"));
        if (TEXT.equals(type)) {
            return text(node, check, keepMarks);
        }
        var handler = schema.node(type).orElse(null);
        boolean leaf = handler != null && handler.content() == Content.NONE;
        var content = leaf ? List.<ObjectNode>of()
                : children(node.get("content"), check, depth + 1, keepMarks && (handler == null || handler.keepsMarks()));
        if (handler == null || !handler.feature().map(check::allows).orElse(true)) {
            return content;
        }
        var attrs = handler.attrs(node.get("attrs"), check).orElse(null);
        if (attrs == null) {
            return content;
        }
        var kept = NODES.objectNode().put("type", type);
        if (!attrs.isEmpty()) {
            kept.set("attrs", attrs);
        }
        if (!leaf) {
            var arranged = handler.arranged(arrange(handler, content));
            if (arranged.isEmpty() && handler.content() == Content.BLOCKS && !handler.standalone()) {
                // An empty table cell or list item keeps its place (as an empty paragraph, as the editor makes it).
                arranged = List.of(NODES.objectNode().put("type", Paragraph.TYPE));
            }
            if (arranged.isEmpty() && handler.content() != Content.INLINE && !handler.keptEmpty()) {
                return List.of();
            }
            if (!arranged.isEmpty()) {
                kept.set("content", array(arranged));
            }
        }
        return List.of(kept);
    }

    private List<ObjectNode> text(JsonNode node, DocumentCheck check, boolean keepMarks) {
        var value = string(node.get(TEXT));
        var text = value == null ? "" : MisleadingText.without(value.replaceAll("[\\p{Cntrl}&&[^\\n\\t]]", ""));
        if (text.isEmpty()) {
            return List.of();
        }
        var kept = NODES.objectNode().put("type", TEXT).put(TEXT, text);
        var marks = keepMarks ? marks(node.get("marks"), check) : NODES.arrayNode();
        if (!marks.isEmpty()) {
            kept.set("marks", marks);
        }
        return List.of(kept);
    }

    private ArrayNode marks(JsonNode marks, DocumentCheck check) {
        var kept = NODES.arrayNode();
        var seen = new HashSet<String>();
        if (marks != null && marks.isArray()) {
            for (var mark : marks) {
                var type = mark != null && mark.isObject() ? string(mark.get("type")) : null;
                schema.mark(type).filter(handler -> handler.feature().map(check::allows).orElse(true))
                        .filter(handler -> seen.add(handler.type()))
                        .flatMap(handler -> handler.attrs(mark.get("attrs"), check))
                        .ifPresent(attrs -> {
                            var keptMark = NODES.objectNode().put("type", type);
                            if (!attrs.isEmpty()) {
                                keptMark.set("attrs", attrs);
                            }
                            kept.add(keptMark);
                        });
            }
        }
        return kept;
    }

    private boolean isInline(ObjectNode node) {
        var type = string(node.get("type"));
        return TEXT.equals(type) || schema.node(type).map(DocumentNode::inline).orElse(false);
    }

    /** A node's checked content arranged as the node holds it. */
    private List<ObjectNode> arrange(DocumentNode handler, List<ObjectNode> content) {
        return switch (handler.content()) {
            case BLOCKS -> blocks(content);
            case CHILDREN -> only(handler, content);
            default -> inline(content);
        };
    }

    /** Blocks, with runs of text put into paragraphs; a part found out of its parent gives up its content. */
    private List<ObjectNode> blocks(List<ObjectNode> nodes) {
        var kept = new ArrayList<ObjectNode>();
        var run = new ArrayList<ObjectNode>();
        for (var node : nodes) {
            if (isInline(node)) {
                run.add(node);
                continue;
            }
            paragraphOf(run, kept);
            if (schema.node(string(node.get("type"))).map(DocumentNode::standalone).orElse(true)) {
                kept.add(node);
            } else {
                kept.addAll(blocks(children(node)));
            }
        }
        paragraphOf(run, kept);
        return kept;
    }

    private static void paragraphOf(List<ObjectNode> run, List<ObjectNode> into) {
        if (!run.isEmpty()) {
            into.add(NODES.objectNode().put("type", Paragraph.TYPE).set("content", array(run)));
            run.clear();
        }
    }

    /** Text and line breaks only: blocks found here give up their text. */
    private List<ObjectNode> inline(List<ObjectNode> nodes) {
        var kept = new ArrayList<ObjectNode>();
        for (var node : nodes) {
            if (isInline(node)) {
                kept.add(node);
            } else {
                var nested = new ArrayList<ObjectNode>();
                children(node).forEach(nested::add);
                kept.addAll(inline(nested));
            }
        }
        return kept;
    }

    /**
     * The parent's child types only, at most its number: anything else is put into a child of the first type, or left
     * out when that is a leaf.
     */
    private List<ObjectNode> only(DocumentNode parent, List<ObjectNode> nodes) {
        var kept = new ArrayList<ObjectNode>();
        var wrapper = schema.node(parent.childTypes().getFirst()).orElseThrow();
        for (var node : nodes) {
            if (kept.size() >= parent.maxChildren()) {
                break;
            }
            if (parent.childTypes().contains(string(node.get("type")))) {
                kept.add(node);
                continue;
            }
            if (wrapper.content() == Content.NONE) {
                continue;
            }
            var content = arrange(wrapper, List.of(node));
            if (!content.isEmpty()) {
                kept.add(NODES.objectNode().put("type", wrapper.type()).set("content", array(content)));
            }
        }
        return kept;
    }

    private String plainText(ObjectNode doc) {
        var text = new StringBuilder();
        children(doc).forEach(node -> plainText(node, text));
        return BLANKS_AT_LINE_END.matcher(text).replaceAll("\n").replaceAll("\\n{3,}", "\n\n").strip();
    }

    private void plainText(ObjectNode node, StringBuilder text) {
        var type = string(node.get("type"));
        if (TEXT.equals(type)) {
            text.append(string(node.get(TEXT)));
            return;
        }
        var handler = schema.node(type).orElseThrow();
        int start = text.length();
        if (handler.content() == Content.NONE) {
            text.append(handler.plainText(node.get("attrs")));
        }
        children(node).forEach(child -> plainText(child, text));
        if (!handler.inline() && !text.isEmpty() && text.charAt(text.length() - 1) != '\n') {
            text.append('\n');
        } else if (handler.content() == Content.INLINE && text.length() == start && !text.isEmpty()) {
            text.append('\n'); // an empty paragraph is a blank line
        }
    }

    private void render(ObjectNode node, Html html, RenderContext context) {
        var type = string(node.get("type"));
        if (TEXT.equals(type)) {
            var closing = new ArrayList<String>();
            var marks = node.get("marks");
            if (marks != null) {
                for (var mark : marks) {
                    closing.addFirst(schema.mark(string(mark.get("type"))).orElseThrow().open(mark.get("attrs"), html));
                }
            }
            html.text(string(node.get(TEXT)));
            closing.forEach(html::close);
            return;
        }
        var attrs = node.get("attrs");
        var handler = schema.node(type).orElseThrow();
        handler.render(attrs == null ? NODES.objectNode() : attrs, html, () -> {
            var children = children(node);
            var inside = handler.inside(context, children.size());
            children.forEach(child -> render(child, html, inside));
            if (BlankLines.endsIn(node)) {
                html.open("br");
            }
        }, context);
    }

    /** The text of a text node, {@code null} for any other. */
    static String textOf(ObjectNode node) {
        return TEXT.equals(string(node.get("type"))) ? string(node.get(TEXT)) : null;
    }

    static List<ObjectNode> children(JsonNode node) {
        var content = node.get("content");
        var list = new ArrayList<ObjectNode>();
        if (content != null && content.isArray()) {
            content.forEach(child -> list.add((ObjectNode) child));
        }
        return list;
    }

    private static ArrayNode array(List<ObjectNode> nodes) {
        var array = NODES.arrayNode();
        nodes.forEach(array::add);
        return array;
    }

    static String string(JsonNode node) {
        return node != null && node.isString() ? node.stringValue() : null;
    }
}
