package com.javaboard.service.editor;

import com.javaboard.service.editor.parts.Paragraph;
import tools.jackson.databind.node.ObjectNode;

import java.util.List;

/** The blank lines of a document ({@link RichDocuments}), which the post shows as the editor did. */
final class BlankLines {

    private BlankLines() {
    }

    /** The blocks without the blank lines before and after everything: the editor always keeps one at the end. */
    static List<ObjectNode> withoutOuter(List<ObjectNode> blocks) {
        int from = 0;
        int to = blocks.size();
        while (from < to && isBlank(blocks.get(from))) {
            from++;
        }
        while (to > from && isBlank(blocks.get(to - 1))) {
            to--;
        }
        return blocks.subList(from, to);
    }

    /** Whether the block is a paragraph whose last line is blank: a browser shows that line only with a {@code <br>} in it. */
    static boolean endsIn(ObjectNode block) {
        if (!isParagraph(block)) {
            return false;
        }
        for (var part : RichDocuments.children(block).reversed()) {
            var text = RichDocuments.textOf(part);
            if (text == null || !text.isBlank()) {
                return text == null; // a line break, or something to see
            }
        }
        return true;
    }

    private static boolean isBlank(ObjectNode block) {
        return isParagraph(block) && RichDocuments.children(block).stream().map(RichDocuments::textOf)
                .allMatch(text -> text == null || text.isBlank());
    }

    private static boolean isParagraph(ObjectNode block) {
        return Paragraph.TYPE.equals(RichDocuments.string(block.get("type")));
    }
}
