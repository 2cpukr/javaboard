// Writing above a picture. Over one that opens the text or stands right below another there is no line to click, so a
// place to begin one is always in sight there; it is drawn only and never part of the document. A line begun there, or
// with the picture's own button, goes again when the writer leaves it empty.
import { Extension } from '@tiptap/core';
import { Plugin, PluginKey, TextSelection } from '@tiptap/pm/state';
import { Decoration, DecorationSet } from '@tiptap/pm/view';
import { isBlank, ROW } from './below.js';

const KEY = new PluginKey('writeAbove');
const PICTURES = ['image', ROW, 'youtube', 'tiktok'];
const isPicture = (node) => Boolean(node) && PICTURES.includes(node.type.name);

/** Whether the line begun at this position still stands empty over its picture. */
function isUnused(doc, at) {
    const { nodeAfter, parent } = doc.resolve(at);
    return isBlank(nodeAfter) && isPicture(parent.maybeChild(doc.resolve(at).index() + 1));
}

/** Puts the cursor on an empty line over the picture at this position, a new one unless it has one already. */
export function writeAbove(view, at) {
    const { schema, tr } = view.state;
    const before = tr.doc.resolve(at).nodeBefore;
    if (isBlank(before)) {
        tr.setSelection(TextSelection.create(tr.doc, at - 1));
    } else {
        tr.insert(at, schema.nodes.paragraph.create()).setSelection(TextSelection.create(tr.doc, at + 1)).setMeta(KEY, { begun: at });
    }
    // Marks of its own, though none: see below.js on composing next to a picture.
    view.dispatch(tr.setStoredMarks([]).scrollIntoView());
    view.focus();
}

/** The document without a line that was begun and not written in, for sending: the cursor may still stand there. */
export function documentOf(state) {
    const begun = KEY.getState(state);
    return begun === null ? state.doc : state.tr.delete(begun, begun + 2).doc;
}

function place(view, getPos) {
    const element = document.createElement('div');
    element.className = 'rich-above';
    element.contentEditable = 'false';
    element.setAttribute('aria-hidden', 'true');
    // Its sign comes from the stylesheet, in an element of its own. In an empty place, or in one with words, Chrome looks
    // for the line to write in, and what a phone's keyboard or the composing of Korean gives goes astray.
    element.append(document.createElement('span'));
    // The press would move the cursor away; a phone brings up its keyboard on the click.
    element.addEventListener('mousedown', (event) => event.preventDefault());
    element.addEventListener('click', () => writeAbove(view, getPos()));
    return element;
}

export const WriteAbove = Extension.create({
    name: 'writeAbove',
    addProseMirrorPlugins() {
        return [new Plugin({
            key: KEY,
            state: {
                init: () => null,
                apply(tr, begun) {
                    const meta = tr.getMeta(KEY);
                    if (meta) return meta.begun;
                    if (begun === null || !tr.docChanged) return begun;
                    // A picture put in at the line comes before it.
                    const { pos, deleted } = tr.mapping.mapResult(begun, 1);
                    return !deleted && isUnused(tr.doc, pos) ? pos : null;
                },
            },
            appendTransaction(transactions, before, state) {
                const { selection, tr } = state;
                const begun = KEY.getState(state);
                if (begun === null || (selection.from === begun + 1 && selection.empty)) return null;
                return tr.delete(begun, begun + 2).setMeta(KEY, { begun: null }).setMeta('addToHistory', false);
            },
            props: {
                decorations({ doc }) {
                    const places = [];
                    let above = null;
                    doc.forEach((node, at) => {
                        if (isPicture(node) && (!above || isPicture(above))) {
                            places.push(Decoration.widget(at, place, { key: 'above', side: -1, ignoreSelection: true, stopEvent: () => true }));
                        }
                        above = node;
                    });
                    return DecorationSet.create(doc, places);
                },
            },
        })];
    },
});
