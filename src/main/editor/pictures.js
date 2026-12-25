// Pictures and videos put into the text: at the cursor or where they were dropped, never in the place of what is
// selected, and the cursor goes on below them. Several pictures are sent a few at a time and stand in the order they were
// chosen in, whichever arrives first; until then a box holds the place of each and the writer can go on below.
import { Extension } from '@tiptap/core';
import { Fragment, Slice } from '@tiptap/pm/model';
import { NodeSelection, Plugin, PluginKey, Selection, TextSelection } from '@tiptap/pm/state';
import { canSplit, dropPoint, insertPoint } from '@tiptap/pm/transform';
import { Decoration, DecorationSet } from '@tiptap/pm/view';
import { endOf, isBlank, ROW } from './below.js';

const AT_ONCE = 3;
const HELD = new PluginKey('arriving');

/** The places held for pictures on their way ({batch, at, boxes}, the first come first), moving with the text around them. */
export const Arriving = Extension.create({
    name: 'arriving',
    addProseMirrorPlugins() {
        return [new Plugin({
            key: HELD,
            state: {
                init: () => [],
                apply(tr, places) {
                    const { hold, put, release } = tr.getMeta(HELD) || {};
                    const move = (place) => {
                        if (put && place.batch === put.batch) return put.next;
                        // What is written at the place goes below it, unless it is a picture that came first.
                        return tr.mapping.map(place.at, put && place.batch > put.batch ? 1 : -1);
                    };
                    const now = places.filter(({ batch }) => batch !== release).map((place) => ({ ...place, at: move(place) }));
                    return hold ? [...now, hold] : now;
                },
            },
            props: {
                decorations(state) {
                    return DecorationSet.create(state.doc, HELD.getState(state).map(({ batch, at, boxes }) =>
                        Decoration.widget(at, boxes, { key: 'arriving-' + batch, side: -1, ignoreSelection: true })));
                },
            },
        })];
    },
});

/** The place at the position where a block can stand: beside a line at its end, between the halves of one in its middle. */
function openPlace(tr, at, type) {
    const place = insertPoint(tr.doc, at, type);
    if (place !== null) return place;
    if (!canSplit(tr.doc, at)) return tr.doc.resolve(at).after(1);
    tr.split(at);
    return at + 1;
}

/** Puts the cursor on the empty line at the place, at the end of the text a new one; false when something else stands there. */
function goOnAt(tr, place) {
    const { depth, nodeAfter } = tr.doc.resolve(place);
    if (!nodeAfter && !depth) tr.insert(place, tr.doc.type.schema.nodes.paragraph.create());
    if (!isBlank(tr.doc.resolve(place).nodeAfter)) return false;
    tr.setSelection(TextSelection.create(tr.doc, place + 1));
    return true;
}

/** Puts in one picture or video that is there already. */
export function putIn(view, node) {
    const { tr } = view.state;
    const place = openPlace(tr, endOf(tr.selection), node.type);
    tr.insert(place, node);
    if (!goOnAt(tr, place + node.nodeSize)) tr.setSelection(NodeSelection.create(tr.doc, place));
    view.dispatch(tr.scrollIntoView());
    view.focus();
}

/** Puts a video in the place of the line at this position; the cursor goes on below it if it was in that line. */
export function putInPlaceOf(view, at, node) {
    const { selection, tr } = view.state;
    const end = at + tr.doc.nodeAt(at).nodeSize;
    const wasThere = selection.from > at && selection.to < end;
    tr.replaceWith(at, end, node);
    if (wasThere && !goOnAt(tr, at + node.nodeSize)) tr.setSelection(NodeSelection.create(tr.doc, at));
    view.dispatch(wasThere ? tr.scrollIntoView() : tr);
}

/** Runs {@code work(item, number)} for every item, a few at once. */
async function inTurn(items, work) {
    const left = items.entries();
    const next = async () => {
        for (const [number, item] of left) await work(item, number);
    };
    await Promise.all(Array.from({ length: AT_ONCE }, next));
}

function isInSight(view, position) {
    const { top, bottom } = view.coordsAtPos(position);
    return bottom > 0 && top < window.innerHeight;
}

let batches = 0;

/**
 * Sends the pictures and puts them in at the cursor, or at the position they were dropped on. {@code send(file)} gives
 * the picture's node, or null when it was refused; {@code box()} makes what stands in a picture's place until then.
 */
export async function putInPictures(view, files, { type, send, box, droppedAt = null }) {
    const batch = ++batches;
    const boxes = document.createElement('div');
    boxes.className = 'rich-arriving';
    boxes.setAttribute('aria-hidden', 'true');
    boxes.append(...files.map(box));
    hold();
    // Where the cursor is as long as the writer leaves it alone.
    let resting = view.state.selection;
    const heldAt = () => HELD.getState(view.state).find((held) => held.batch === batch).at;

    function hold() {
        const { tr } = view.state;
        const cursor = endOf(tr.selection);
        let at = droppedAt === null ? insertPoint(tr.doc, cursor, type) ?? cursor
            : dropPoint(tr.doc, droppedAt, new Slice(Fragment.from(type.create()), 0, 0)) ?? tr.doc.content.size;
        const $at = tr.doc.resolve(at);
        if ($at.parent.type.name === ROW) at = $at.after();
        if (!goOnAt(tr, at) && droppedAt !== null) tr.setSelection(Selection.near(tr.doc.resolve(at), -1));
        view.dispatch(tr.setMeta(HELD, { hold: { batch, at, boxes } }).scrollIntoView());
        view.focus();
    }
    function put(node) {
        const { tr, selection } = view.state;
        const rests = selection.eq(resting);
        const place = openPlace(tr, heldAt(), type);
        tr.insert(place, node).setMeta(HELD, { put: { batch, next: place + node.nodeSize } });
        // The page follows the cursor down, unless the writer is looking at something else.
        view.dispatch(isInSight(view, selection.head) ? tr.scrollIntoView() : tr);
        if (rests) resting = view.state.selection;
    }
    function release() {
        const { tr, selection } = view.state;
        const last = heldAt() - 1;
        // Between two texts there is no empty line for the cursor: typing makes one below the last picture (below.js).
        if (selection.eq(resting) && selection.head < last && tr.doc.nodeAt(last)?.type === type) {
            tr.setSelection(NodeSelection.create(tr.doc, last));
        }
        view.dispatch(tr.setMeta(HELD, { release: batch }));
    }

    const arrived = [];
    let next = 0;
    try {
        await inTurn(files, async (file, number) => {
            arrived[number] = await send(file);
            for (; arrived[next] !== undefined; next++) {
                boxes.firstChild.remove();
                if (arrived[next]) put(arrived[next]);
            }
        });
    } finally {
        release();
    }
}
