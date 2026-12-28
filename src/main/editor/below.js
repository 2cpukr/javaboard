// Writing with a picture or a video selected goes on below it. Without this the first letter takes the picture's place,
// and Korean, which the keyboard composes, lands above it: the browser looks for a line of text and takes the one above.
// The same goes for the thin cursor between two pictures (Tiptap's gap cursor). Below a picture that stands beside others
// (rows.js) is below them all.
import { Extension } from '@tiptap/core';
import { GapCursor } from '@tiptap/pm/gapcursor';
import { NodeSelection, Plugin, TextSelection } from '@tiptap/pm/state';

const HELD = 'is-held';

/** An empty line. */
export const isBlank = (node) => Boolean(node) && node.type.name === 'paragraph' && !node.content.size;

/** The line of pictures side by side. */
export const ROW = 'imageRow';

/** The end of what is selected, of the whole line when it is a picture beside others. */
export const endOf = ({ $to, to }) => ($to.parent.type.name === ROW ? $to.after() : to);

/** Whether a picture, a line of them, a video or a dividing line is selected as a whole. */
const blockSelected = ({ selection }) => selection instanceof NodeSelection && selection.node.isBlock
    && (selection.node.isAtom || selection.node.type.name === ROW);

/** Puts the cursor on the line below what is selected as a whole, a new one when there is none; false when nothing is. */
export function writeBelow(view) {
    const { selection, schema, tr } = view.state;
    if (!blockSelected(view.state) && !(selection instanceof GapCursor)) return false;
    const end = endOf(selection);
    if (!isBlank(tr.doc.resolve(end).nodeAfter)) tr.insert(end, schema.nodes.paragraph.create());
    view.dispatch(tr.setSelection(TextSelection.create(tr.doc, end + 1)).scrollIntoView());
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
                        const { selection } = view.state;
                        const picture = blockSelected(view.state) && view.nodeDOM(selection.from);
                        if (!writeBelow(view) && !isBlank(selection.$from.parent)) return false;
                        // On an empty line next to a picture the browser would lose its place and leave the first letter
                        // behind. Marks of its own, though none, make ProseMirror hold the empty line open for it,
                        // and the picture keeps its line for words (picture-view.js) until the letter is there.
                        view.dispatch(view.state.tr.setStoredMarks(view.state.storedMarks || []));
                        if (picture) picture.classList.add(HELD);
                        return false;
                    },
                    compositionend(view) {
                        view.dom.querySelectorAll('.' + HELD).forEach((picture) => picture.classList.remove(HELD));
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
