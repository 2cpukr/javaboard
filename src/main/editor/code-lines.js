// Several selected lines as one code block: a log or a list of settings is read, and copied, as a whole. Tiptap's own
// command makes a block of every line.
import { TextSelection } from '@tiptap/pm/state';

/** Puts the selected lines into one code block, as they are; false when it is a single line, or not only lines of text. */
export function joinLines(view) {
    const { schema, selection, tr } = view.state;
    const { $from, $to } = selection;
    const range = $from.blockRange($to);
    if (!range || range.endIndex - range.startIndex < 2) return false;
    // Selected with Shift+↓, the line below is reached at its start only.
    const end = $to.parentOffset ? range.endIndex : range.endIndex - 1;
    // A list's item begins with a line of text.
    if (!range.parent.canReplaceWith(range.startIndex, end, schema.nodes.codeBlock)) return false;
    const lines = [];
    let to = range.start;
    for (let i = range.startIndex; i < end; i++) {
        const line = range.parent.child(i);
        if (!line.isTextblock || line.type.spec.code) return false;
        lines.push(line.textBetween(0, line.content.size, '', (part) => (part.type.name === 'hardBreak' ? '\n' : '')));
        to += line.nodeSize;
    }
    const text = lines.join('\n');
    tr.replaceWith(range.start, to, schema.nodes.codeBlock.create(null, text ? schema.text(text) : null));
    view.dispatch(tr.setSelection(TextSelection.create(tr.doc, range.start + 1 + text.length)).scrollIntoView());
    view.focus();
    return true;
}
