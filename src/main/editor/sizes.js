// How wide a picture is shown: a share of the text's width, so it fits a phone as well as a desktop. Kept as a number
// and written as a class (rich-size-50, rich.css), never as a style attribute; the server checks it again (ImageNode).
// A picture is never shown larger than it is, and one without a size is as wide as the text, or as itself.
import { NodeSelection } from '@tiptap/pm/state';

const STEP = 5;
const SMALLEST = 20;
const FULL = 100;
const NAME = 'rich-size-';
const ALIGN = 'text-align-';
const CORNERS = [['left', 'top'], ['right', 'top'], ['left', 'bottom'], ['right', 'bottom']];

/** The buttons' sizes. */
export const SIZES = [['작게', 40], ['중간', 70], ['꽉 차게', null]];

/** The size to keep for this share, in steps; null for the whole width. */
function kept(share) {
    const size = Math.max(SMALLEST, Math.round(share / STEP) * STEP);
    return size < FULL ? size : null;
}

const sizeClass = (size) => (size ? [NAME + size] : []);
const alignClass = (align) => (align ? [ALIGN + align] : []);

/** The picture's attribute (editor.js). */
export const sizeAttribute = {
    default: null,
    parseHTML: (element) => {
        const name = [...element.classList].find((one) => one.startsWith(NAME));
        return name ? kept(Number(name.slice(NAME.length)) || FULL) : null;
    },
    renderHTML: ({ size }) => ({ class: ['rich-image', ...sizeClass(size)].join(' ') }),
};

/** A picture in the text that keeps its element while its size or alignment changes, so it does not blink. */
export function pictureView(node, addressOf) {
    const { id, alt, width, height, size, textAlign } = node.attrs;
    const dom = document.createElement('img');
    dom.classList.add('rich-image', ...sizeClass(size), ...alignClass(textAlign));
    dom.dataset.editorImageId = id;
    dom.alt = alt || '';
    if (width) dom.setAttribute('width', width);
    if (height) dom.setAttribute('height', height);
    dom.src = addressOf(id);
    let shown = node;
    return {
        dom,
        update(next) {
            const { size: newSize, textAlign: newAlign } = next.attrs;
            if (!next.hasMarkup(shown.type, { ...shown.attrs, size: newSize, ...('textAlign' in next.attrs && { textAlign: newAlign }) })) return false;
            shown = next;
            show(dom, newSize);
            swap(dom, ALIGN, alignClass(newAlign));
            return true;
        },
        // The size being dragged is shown on the element first, and the app puts its pictures in there itself.
        ignoreMutation: () => true,
    };
}

/** Puts these classes in the place of those that start so; what else is said about the picture (that it is selected) stays. */
function swap(picture, start, names) {
    picture.classList.remove(...[...picture.classList].filter((name) => name.startsWith(start)));
    picture.classList.add(...names);
}

/** Shows the picture in this size. */
const show = (picture, size) => swap(picture, NAME, sizeClass(size));

/** Gives the selected picture this size. */
export function resize(view, size) {
    const { selection, tr } = view.state;
    if (selection.node.attrs.size === size) return;
    tr.setNodeAttribute(selection.from, 'size', size);
    view.dispatch(tr.setSelection(NodeSelection.create(tr.doc, selection.from)));
}

/**
 * The corners of the selected picture, which are dragged with a mouse, pen or finger. They stand over the text (in
 * {@code surface}, not in the document) and follow the picture. Returns what to call when another picture, or none
 * (null), is selected.
 */
export function corners(view, surface) {
    const frame = document.createElement('div');
    frame.className = 'rich-corners';
    frame.hidden = true;
    // The buttons beside do the same for the keyboard and a screen reader.
    frame.setAttribute('aria-hidden', 'true');
    const label = document.createElement('span');
    label.className = 'rich-corners-size';
    label.hidden = true;
    frame.append(label);
    surface.append(frame);
    let picture = null;

    function place() {
        if (!picture) return;
        const at = picture.getBoundingClientRect();
        const around = surface.getBoundingClientRect();
        frame.style.setProperty('--at-left', at.left - around.left + 'px');
        frame.style.setProperty('--at-top', at.top - around.top + 'px');
        frame.style.setProperty('--at-width', at.width + 'px');
        frame.style.setProperty('--at-height', at.height + 'px');
    }

    /** The width a picture may take where it stands. */
    function room() {
        const { paddingLeft, paddingRight } = getComputedStyle(picture.parentElement);
        return picture.parentElement.clientWidth - parseFloat(paddingLeft) - parseFloat(paddingRight);
    }

    function drag(event, side) {
        if (event.button || !picture) return;
        event.preventDefault();
        const corner = event.currentTarget;
        const { size: before, textAlign } = view.state.selection.node.attrs;
        // A picture in the middle grows to both sides: its corner stays under the pointer.
        const sides = textAlign === 'center' ? 2 : 1;
        const whole = room();
        const from = { x: event.clientX, width: picture.getBoundingClientRect().width };
        let size = before;
        const preview = (next) => {
            size = next;
            show(picture, next);
            label.textContent = (next || FULL) + '%';
            place();
        };
        const move = (moved) => {
            const wider = (moved.clientX - from.x) * (side === 'left' ? -1 : 1) * sides;
            if (wider || size !== before) preview(kept((from.width + wider) / whole * 100));
            label.hidden = false;
        };
        const end = (done) => {
            corner.removeEventListener('pointermove', move);
            ['pointerup', 'pointercancel'].forEach((name) => corner.removeEventListener(name, end));
            label.hidden = true;
            if (done.type === 'pointerup' && size !== before) resize(view, size);
            else preview(before);
        };
        corner.setPointerCapture(event.pointerId);
        corner.addEventListener('pointermove', move);
        ['pointerup', 'pointercancel'].forEach((name) => corner.addEventListener(name, end));
    }

    CORNERS.forEach(([side, edge]) => {
        const corner = document.createElement('span');
        corner.className = `rich-corner rich-corner-${side} rich-corner-${edge}`;
        // The picture stays selected and the text keeps the focus.
        corner.addEventListener('mousedown', (event) => event.preventDefault());
        corner.addEventListener('pointerdown', (event) => drag(event, side));
        frame.append(corner);
    });

    // Pictures arriving above move it, and it grows when it arrives itself.
    const sizes = new ResizeObserver(place);
    sizes.observe(view.dom);
    // A wide table slides sideways.
    view.dom.addEventListener('scroll', place, true);

    return (selected) => {
        if (selected !== picture) {
            if (picture) sizes.unobserve(picture);
            if (selected) sizes.observe(selected);
            picture = selected;
            frame.hidden = !picture;
        }
        place();
    };
}
