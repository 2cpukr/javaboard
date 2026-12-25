// Writing with a picture or a video selected goes on below it. Without this the first letter takes the picture's place,
// and Korean, which the keyboard composes, lands above it: the browser looks for a line of text and takes the one above.
// The same goes for the thin cursor between two pictures (Tiptap's gap cursor).
import { Extension } from '@tiptap/core';
import { GapCursor } from '@tiptap/pm/gapcursor';
import { NodeSelection, Plugin, TextSelection } from '@tiptap/pm/state';

/** An empty line. */
export const isBlank = (node) => Boolean(node) && node.type.name === 'paragraph' && !node.content.size;

/** Whether a picture, a video or a dividing line is selected as a whole. */
const blockSelected = ({ selection }) => selection instanceof NodeSelection && selection.node.isBlock && selection.node.isAtom;

/** Puts the cursor on the line below what is selected as a whole, a new one when there is none; false when nothing is. */
export function writeBelow(view) {
    const { selection, schema, tr } = view.state;
    if (!blockSelected(view.state) && !(selection instanceof GapCursor)) return false;
    if (!isBlank(tr.doc.resolve(selection.to).nodeAfter)) tr.insert(selection.to, schema.nodes.paragraph.create());
    view.dispatch(tr.setSelection(TextSelection.create(tr.doc, selection.to + 1)).scrollIntoView());
    return true;
}

function type(view, text) {
    if (!writeBelow(view)) return false;
    view.dispatch(view.state.tr.insertText(text).scrollIntoView());
    return true;
}

export const WriteBelow = Extension.create({
    name: 'writeBelow',
    addProseMirrorPlugins() {
        return [new Plugin({
            props: {
                handleTextInput: (view, from, to, text) => type(view, text),
                handleDOMEvents: {
                    // Before the browser looks for a line to compose in; by beforeinput it has found one.
                    compositionstart(view) {
                        writeBelow(view);
                        return false;
                    },
                    // A phone's keyboard sends letters and Enter without a key press ProseMirror acts on.
                    beforeinput(view, event) {
                        if (event.inputType !== 'insertText' || !event.data || !type(view, event.data)) return false;
                        event.preventDefault();
                        return true;
                    },
                    keydown(view, event) {
                        if (event.key !== 'Enter' || event.isComposing || !writeBelow(view)) return false;
                        event.preventDefault();
                        return true;
                    },
                },
            },
        })];
    },
});
