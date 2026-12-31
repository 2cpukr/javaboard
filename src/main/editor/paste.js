// What is written elsewhere, as the post keeps it: every line of plain text a paragraph, the blank ones too, and tables
// at most as large as the server keeps them (TableParts). What Word makes of it is read in office.js.
import { Extension } from '@tiptap/core';
import { Fragment, Slice } from '@tiptap/pm/model';
import { Plugin } from '@tiptap/pm/state';
import { TableMap } from '@tiptap/pm/tables';

export const TABLE_MAX_ROWS = 30;
export const TABLE_MAX_COLUMNS = 10;

/** Plain text (a memo pad's) as paragraphs, as if its lines were typed here. */
export function linesOf(text, $context) {
    const { schema } = $context.doc.type;
    const marks = $context.marks();
    const lines = text.replace(/\r\n?/g, '\n').replace(/\n$/, '').split('\n');
    return Slice.maxOpen(Fragment.from(lines.map((line) => schema.nodes.paragraph.create(null, line ? schema.text(line, marks) : null))));
}

/**
 * The address copied from a browser's address bar (Edge, Whale), which gives the page's title as a link along with it;
 * null for anything else. The post keeps the address: readers see where it leads, and it can have its summary below.
 */
export function addressOf(clipboard) {
    const address = clipboard.getData('text/plain').trim();
    if (!/^https?:\/\/\S+$/i.test(address)) return null;
    const { body } = new DOMParser().parseFromString(clipboard.getData('text/html'), 'text/html');
    const links = body.querySelectorAll('a[href]');
    return links.length === 1 && links[0].textContent.trim() === body.textContent.trim() ? address : null;
}

/** The cells as a post keeps them: aligned as their lines are, and no widths. */
function plainCells(fragment) {
    const nodes = [];
    fragment.forEach((node) => {
        if (node.isTextblock || node.isLeaf) {
            nodes.push(node);
            return;
        }
        let { attrs, content } = node;
        if (/^table(Cell|Header)$/.test(node.type.name)) {
            const { align } = attrs;
            attrs = { ...attrs, align: null, colwidth: null };
            if (align === 'right' || align === 'center') content = aligned(content, align);
        }
        nodes.push(node.type.create(attrs, plainCells(content)));
    });
    return Fragment.from(nodes);
}

function aligned(lines, align) {
    const nodes = [];
    lines.forEach((line) => nodes.push('textAlign' in line.attrs && line.isTextblock && !line.attrs.textAlign
        ? line.type.create({ ...line.attrs, textAlign: align }, line.content) : line));
    return Fragment.from(nodes);
}

/** What is pasted; a table of one cell is its words. */
export function plainTables(slice) {
    const { content } = slice;
    const only = content.childCount === 1 && content.firstChild;
    if (only && only.type.name === 'table' && only.childCount === 1 && only.firstChild.childCount === 1) {
        return Slice.maxOpen(only.firstChild.firstChild.content);
    }
    return new Slice(plainCells(content), slice.openStart, slice.openEnd);
}

/** Takes the rows and columns past the most off the table at this position; merged cells that reach past end there. */
function cut(tr, table, at) {
    const map = TableMap.get(table);
    if (map.height <= TABLE_MAX_ROWS && map.width <= TABLE_MAX_COLUMNS) return;
    const inside = at + 1;
    const place = (position) => tr.mapping.map(inside + position);
    table.forEach((row, offset, index) => {
        if (index >= TABLE_MAX_ROWS) {
            tr.delete(place(offset), place(offset + row.nodeSize));
            return;
        }
        row.forEach((cell, cellOffset) => {
            const position = offset + 1 + cellOffset;
            const { left, right, bottom } = map.findCell(position);
            if (left >= TABLE_MAX_COLUMNS) {
                tr.delete(place(position), place(position + cell.nodeSize));
            } else if (right > TABLE_MAX_COLUMNS || bottom > TABLE_MAX_ROWS) {
                tr.setNodeMarkup(place(position), null, { ...cell.attrs, colwidth: null,
                    colspan: Math.min(right, TABLE_MAX_COLUMNS) - left,
                    rowspan: Math.min(cell.attrs.rowspan, TABLE_MAX_ROWS - index) });
            }
        });
    });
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
                doc.descendants((node, at) => {
                    if (node.type.name === 'table') cut(tr, node, at);
                    return !node.isTextblock;
                });
                if (!tr.docChanged) return null;
                onCut();
                return tr;
            },
        })];
    },
});
