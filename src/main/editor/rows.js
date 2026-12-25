// Two or three pictures side by side: a line that holds nothing but pictures. They are all as high, each as wide as its
// shape asks for (rich.css), so sizes and alignment do not count in it.
import { Node } from '@tiptap/core';
import { NodeSelection, Plugin } from '@tiptap/pm/state';
import { isBlank, ROW } from './below.js';

/** As the server keeps (ImageRow). */
const MOST = 3;

/** The line the selected picture stands in, {at, node, index}, or null. */
export function rowOf({ $from }) {
    return $from.parent.type.name === ROW ? { at: $from.before(), node: $from.parent, index: $from.index() } : null;
}

const childrenOf = (node) => Array.from({ length: node.childCount }, (_, i) => node.child(i));

/** Keeps every line at two or three pictures, whatever took one away or put one in. */
const keepLines = new Plugin({
    appendTransaction(transactions, before, { doc, tr }) {
        if (!transactions.some(({ docChanged }) => docChanged)) return null;
        doc.descendants((node, position) => {
            if (node.type.name !== ROW) return !node.isTextblock;
            if (node.childCount > 1 && node.childCount <= MOST) return false;
            const pictures = childrenOf(node);
            const lines = [];
            while (pictures.length) {
                const some = pictures.splice(0, MOST);
                lines.push(some.length > 1 ? node.type.create(null, some) : some[0]);
            }
            const from = tr.mapping.map(position);
            tr.replaceWith(from, from + node.nodeSize, lines);
            return false;
        });
        return tr.docChanged ? tr : null;
    },
});

export const ImageRow = Node.create({
    name: ROW,
    group: 'block',
    content: 'image+',
    isolating: true,
    allowGapCursor: false,
    parseHTML: () => [{ tag: 'div.rich-row' }],
    renderHTML: () => ['div', { class: 'rich-row' }, 0],
    addProseMirrorPlugins: () => [keepLines],
});

/** The picture or line with room for one more next to the selected picture, over blank lines: the one below it first. */
function neighbor({ $from, node }) {
    const { parent } = $from;
    for (const step of [1, -1]) {
        let index = $from.index() + step;
        while (isBlank(parent.maybeChild(index))) index += step;
        const found = parent.maybeChild(index);
        if (found && (found.type === node.type || (found.type.name === ROW && found.childCount < MOST))) return { found, index, step };
    }
    return null;
}

/** Whether the selected picture has another one to stand beside. */
export const canJoin = (selection) => !rowOf(selection) && Boolean(neighbor(selection));

/** Puts the selected picture and the one next to it side by side. */
export function join(view) {
    const { selection, schema, tr } = view.state;
    const { found, index, step } = neighbor(selection);
    const { $from, node } = selection;
    const plain = (picture) => picture.type.create({ ...picture.attrs, size: null, ...('textAlign' in picture.attrs && { textAlign: null }) });
    const others = (found.type === node.type ? [found] : childrenOf(found)).map(plain);
    const pictures = step > 0 ? [plain(node), ...others] : [...others, plain(node)];
    const other = $from.posAtIndex(index);
    const from = Math.min(selection.from, other);
    tr.replaceWith(from, Math.max(selection.to, other + found.nodeSize), schema.nodes[ROW].create(null, pictures));
    const place = from + 1 + (step > 0 ? 0 : others.length);
    view.dispatch(tr.setSelection(NodeSelection.create(tr.doc, place)).scrollIntoView());
}

/** Puts the pictures of the selected one's line below each other again. */
export function part(view) {
    const { selection, tr } = view.state;
    const { at, node, index } = rowOf(selection);
    tr.replaceWith(at, at + node.nodeSize, childrenOf(node));
    view.dispatch(tr.setSelection(NodeSelection.create(tr.doc, at + index)).scrollIntoView());
}

/** Whether another picture stands on that side (-1 left, 1 right) of the selected one in its line. */
export function hasBeside(selection, step) {
    const row = rowOf(selection);
    return Boolean(row && row.node.maybeChild(row.index + step));
}

/** Changes places with the picture on that side. */
export function moveBeside(view, step) {
    const { selection, tr } = view.state;
    if (!hasBeside(selection, step)) return;
    const { at, node, index } = rowOf(selection);
    const pictures = childrenOf(node);
    [pictures[index], pictures[index + step]] = [pictures[index + step], pictures[index]];
    tr.replaceWith(at + 1, at + node.nodeSize - 1, pictures);
    view.dispatch(tr.setSelection(NodeSelection.create(tr.doc, at + 1 + index + step)));
    view.focus();
}
