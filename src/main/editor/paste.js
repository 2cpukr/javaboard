// What is written elsewhere, as the post keeps it: every line of plain text a paragraph, the blank ones too, and tables
// without merged cells, at most as large as the server keeps them (TableParts).
import { Extension } from '@tiptap/core';
import { Fragment, Slice } from '@tiptap/pm/model';
import { Plugin } from '@tiptap/pm/state';

export const TABLE_MAX_ROWS = 30;
export const TABLE_MAX_COLUMNS = 10;

/** Plain text (a memo pad's) as paragraphs, as if its lines were typed here. */
export function linesOf(text, $context) {
    const { schema } = $context.doc.type;
    const marks = $context.marks();
    const lines = text.replace(/\r\n?/g, '\n').replace(/\n$/, '').split('\n');
    return Slice.maxOpen(Fragment.from(lines.map((line) => schema.nodes.paragraph.create(null, line ? schema.text(line, marks) : null))));
}

/** Whether what was copied holds words or a table, and how many pictures of its own (they stay behind). */
export function inPage(html) {
    const { body } = new DOMParser().parseFromString(html, 'text/html');
    body.querySelectorAll('style, script').forEach((element) => element.remove());
    // Not the small marks between words.
    const isPicture = (image) => !(parseInt(image.getAttribute('width'), 10) <= 32);
    return {
        words: Boolean(body.querySelector('table') || body.textContent.trim()),
        pictures: [...body.querySelectorAll('img:not([data-editor-image-id])')].filter(isPicture).length,
    };
}

/** The table without merged cells: one stands in the first of its places, the others are empty, as is what a row lacks. */
function unmerged(table) {
    const rows = Array.from({ length: table.childCount }, () => []);
    table.forEach((row, _, r) => row.forEach((cell) => {
        const { colspan, rowspan } = cell.attrs;
        let c = 0;
        while (rows[r][c]) c++;
        for (let down = 0; down < rowspan && r + down < rows.length; down++) {
            for (let right = 0; right < colspan; right++) {
                rows[r + down][c + right] = down || right ? cell.type.createAndFill()
                    : cell.type.create({ ...cell.attrs, colspan: 1, rowspan: 1 }, withPlainTables(cell.content));
            }
        }
    }));
    const { tableRow, tableCell } = table.type.schema.nodes;
    const columns = Math.max(...rows.map((row) => row.length));
    return table.type.create(table.attrs, rows.map((row) => tableRow.create(null,
        Array.from({ length: columns }, (_, c) => row[c] || tableCell.createAndFill()))));
}

function withPlainTables(fragment) {
    const nodes = [];
    fragment.forEach((node) => nodes.push(node.type.name === 'table' ? unmerged(node)
        : node.isTextblock || node.isLeaf ? node : node.copy(withPlainTables(node.content))));
    return Fragment.from(nodes);
}

/** What is pasted, its tables without merged cells; a table of one cell is its words. */
export function plainTables({ content, openStart, openEnd }) {
    const only = content.childCount === 1 && content.firstChild;
    if (only && only.type.name === 'table' && only.childCount === 1 && only.firstChild.childCount === 1) {
        return Slice.maxOpen(only.firstChild.firstChild.content);
    }
    return new Slice(withPlainTables(content), openStart, openEnd);
}

/** Keeps tables at the server's size, whichever way they grew larger; {@code onCut()} then says so. */
export const TableSize = Extension.create({
    name: 'tableSize',
    addOptions: () => ({ onCut: () => {} }),
    addProseMirrorPlugins() {
        const { onCut } = this.options;
        return [new Plugin({
            appendTransaction(transactions, before, { doc, tr }) {
                if (!transactions.some(({ docChanged }) => docChanged)) return null;
                const cut = (node, most, at) => {
                    if (node.childCount <= most) return;
                    let from = at + 1;
                    for (let i = 0; i < most; i++) from += node.child(i).nodeSize;
                    tr.delete(tr.mapping.map(from), tr.mapping.map(at + node.nodeSize - 1));
                };
                doc.descendants((node, at) => {
                    if (node.type.name === 'table') cut(node, TABLE_MAX_ROWS, at);
                    if (node.type.name === 'tableRow') cut(node, TABLE_MAX_COLUMNS, at);
                    return !node.isTextblock;
                });
                if (!tr.docChanged) return null;
                onCut();
                return tr;
            },
        })];
    },
});
