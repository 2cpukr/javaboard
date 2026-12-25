// A picture in the text with the line below it that says what it shows. The line is a box of its own in the picture's
// element, not a part of the document's text: it is written into the picture's attribute as it is typed. An empty one is
// seen only while its picture is selected (rich.css).
import { NodeSelection } from '@tiptap/pm/state';
import { writeBelow } from './below.js';
import { align, show, swap } from './sizes.js';

/** As the server keeps it (ImageNode). */
const CAPTION_MAX = 200;
const NARROWEST = 3;
const WIDEST = 30;
const SHAPE = 'rich-shape-';

/** The class for a picture's shape, its width in tenths of its height, by which pictures side by side share a line. */
const shapeOf = (width, height) => [SHAPE + Math.min(Math.max(Math.round(10 * width / height), NARROWEST), WIDEST)];

/** The words as one line. */
const oneLine = (text) => text.replace(/\s*\n\s*/g, ' ');

/** The element stays while the picture's size, alignment or words change, so the picture does not blink. */
export function pictureView({ node, view, getPos }, addressOf) {
    const { id, alt, width, height } = node.attrs;
    const dom = document.createElement('figure');
    dom.className = 'rich-figure';
    const image = document.createElement('img');
    image.className = 'rich-image';
    image.dataset.editorImageId = id;
    image.alt = alt || '';
    if (width) image.setAttribute('width', width);
    if (height) image.setAttribute('height', height);
    if (width && height) swap(dom, SHAPE, shapeOf(width, height));
    image.addEventListener('load', () => swap(dom, SHAPE, shapeOf(image.naturalWidth, image.naturalHeight)));
    image.src = addressOf(id);

    const caption = document.createElement('figcaption');
    const words = document.createElement('textarea');
    words.className = 'rich-caption';
    words.rows = 1;
    words.maxLength = CAPTION_MAX;
    words.placeholder = '사진 설명 쓰기';
    words.setAttribute('aria-label', '사진 설명');
    caption.append(words);
    dom.append(image, caption);

    let shown = node;
    function draw() {
        const text = shown.attrs.caption || '';
        // Not while it says so already: the keyboard may be composing a letter in it.
        if (oneLine(words.value) !== text) words.value = text;
        // The box is as high as these words (rich.css).
        caption.dataset.words = words.value;
        show(dom, shown.attrs.size);
        align(dom, shown.attrs.textAlign);
    }
    draw();

    let visit = null;
    words.addEventListener('focus', () => {
        // Undone at once, what is written in one go.
        visit = {};
        // Firefox moves no cursor in a box that stands in something that can be dragged.
        dom.draggable = false;
        const { selection, tr } = view.state;
        const at = getPos();
        if (selection.from !== at || !(selection instanceof NodeSelection)) view.dispatch(tr.setSelection(NodeSelection.create(tr.doc, at)));
    });
    words.addEventListener('blur', () => { dom.draggable = true; });
    words.addEventListener('input', () => {
        view.dispatch(view.state.tr.setNodeAttribute(getPos(), 'caption', oneLine(words.value)).setMeta('composition', visit));
    });
    words.addEventListener('keydown', (event) => {
        if (event.key !== 'Enter' || event.isComposing) return;
        event.preventDefault();
        writeBelow(view);
        view.focus();
    });

    return {
        dom,
        update(next) {
            const { size, textAlign, caption: text } = next.attrs;
            if (!next.hasMarkup(shown.type, { ...shown.attrs, size, caption: text, ...('textAlign' in next.attrs && { textAlign }) })) return false;
            shown = next;
            draw();
            return true;
        },
        selectNode() {
            dom.classList.add('is-selected');
            image.classList.add('ProseMirror-selectednode');
        },
        deselectNode() {
            dom.classList.remove('is-selected');
            image.classList.remove('ProseMirror-selectednode');
        },
        // What happens in the words' box is its own.
        stopEvent: (event) => event.target === words,
        // The size being dragged is shown on the element first, and the app puts its pictures in there itself.
        ignoreMutation: () => true,
    };
}
