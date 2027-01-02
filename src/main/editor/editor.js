// The post editor (웹편집기): Tiptap (MIT) bundled by scripts/build-editor.sh into
// src/main/resources/static/site-ui/editor.js, loaded only by the post form of boards that use it.
//
// The server decides what is allowed (data-features, site setting editor.features) and checks every document again
// (RichDocuments), so this script only offers those tools. Nothing here writes a style attribute or an inline style
// tag: alignment and colors are classes, the editor's CSS lives in site.css (injectCSS off), so the page keeps its
// Content-Security-Policy. Images are uploaded to this site and kept by number; videos by their YouTube or TikTok id.
//
// The member app shows the same editor in a web view (site-ui/app-editor.js): it starts it itself
// (window.javaboardRichEditor.start) and gives a host, because there the app picks, uploads and fetches the pictures.
import { Editor, Extension, getHTMLFromFragment, Mark, Node } from '@tiptap/core';
import { closeHistory } from '@tiptap/pm/history';
import { EditorState, NodeSelection, Selection } from '@tiptap/pm/state';
import { TableMap } from '@tiptap/pm/tables';
import StarterKit from '@tiptap/starter-kit';
import { TableKit } from '@tiptap/extension-table';
import Highlight from '@tiptap/extension-highlight';
import { OrderedList, TaskList, TaskItem } from '@tiptap/extension-list';
import { Details, DetailsSummary, DetailsContent } from '@tiptap/extension-details';
import { documentOf, WriteAbove, writeAbove } from './above.js';
import { endOf, isBlank, ROW, writeBelow, WriteBelow } from './below.js';
import { joinLines } from './code-lines.js';
import { icon, logo } from './icons.js';
import { addressOf, linesOf, plainTables, TABLE_MAX_COLUMNS, TABLE_MAX_ROWS, TableSize } from './paste.js';
import { copied, readable } from './office.js';
import { phoneTools } from './phone-tools.js';
import { Arriving, putIn, putInPictures, putInPlaceOf } from './pictures.js';
import { IMAGE_TYPES, pictureSender, refusals } from './sending.js';
import { pictureView } from './picture-view.js';
import { canJoin, hasBeside, ImageRow, join, moveBeside, part, rowOf } from './rows.js';
import { corners, resize, sizeAttribute, SIZES } from './sizes.js';

const ALIGNMENTS = ['center', 'right', 'justify'];
/** What was told stays this long at least, then goes with the next change. */
const TOLD_MS = 10_000;
const YOUTUBE_ID = /^[A-Za-z0-9_-]{11}$/;
const TIKTOK_ID = /^\d{1,25}$/;
/** Alignment of paragraphs, headings and pictures, written as a class (text-align-center). */
const ALIGNED = ['paragraph', 'heading', 'image'];
const TextAlign = Extension.create({
    name: 'textAlign',
    addGlobalAttributes() {
        return [{
            types: ALIGNED,
            attributes: {
                textAlign: {
                    default: null,
                    parseHTML: (element) => ALIGNMENTS.find((value) => element.classList.contains('text-align-' + value)) || null,
                    renderHTML: (attributes) => (attributes.textAlign ? { class: 'text-align-' + attributes.textAlign } : {}),
                },
            },
        }];
    },
    addCommands() {
        return {
            setTextAlign: (value) => ({ tr, dispatch }) => {
                const align = ALIGNMENTS.includes(value) ? value : null;
                const { from, to } = tr.selection;
                let found = false;
                tr.doc.nodesBetween(from, to, (node, position, parent) => {
                    if (!ALIGNED.includes(node.type.name) || parent.type.name === ROW) return;
                    found = true;
                    // Only the attribute, so a selected picture stays selected.
                    if (dispatch && node.attrs.textAlign !== align) tr.setNodeAttribute(position, 'textAlign', align);
                });
                return found;
            },
        };
    },
});

/** Text in one of the site's colors, written as a class (text-color-red). */
function textColor(colors) {
    return Mark.create({
        name: 'textColor',
        addAttributes() {
            return {
                color: {
                    default: null,
                    parseHTML: (element) => (colors.includes(element.getAttribute('data-color')) ? element.getAttribute('data-color') : null),
                },
            };
        },
        parseHTML() {
            return [{ tag: 'span[data-color]' }];
        },
        renderHTML({ HTMLAttributes }) {
            const color = colors.includes(HTMLAttributes.color) ? HTMLAttributes.color : null;
            return ['span', color ? { class: 'text-color-' + color, 'data-color': color } : {}, 0];
        },
        addCommands() {
            return {
                setTextColor: (color) => ({ commands }) => (colors.includes(color)
                    ? commands.setMark(this.name, { color }) : commands.unsetMark(this.name)),
            };
        },
    });
}

/** An image uploaded to this site, kept as its number; {@code addressOf} gives the address it is shown from. */
function editorImage(addressOf) {
    return Node.create({
        name: 'image',
        group: 'block',
        atom: true,
        draggable: true,
        addAttributes() {
            return {
                id: { default: null, parseHTML: (element) => element.getAttribute('data-editor-image-id') },
                alt: { default: '', parseHTML: (element) => element.getAttribute('alt') || '' },
                // Of a picture sent just now, so its place is as high as it is before it shows; not kept by the server.
                width: { default: null },
                height: { default: null },
                size: sizeAttribute,
                caption: { default: '', rendered: false },
            };
        },
        parseHTML() {
            return [{
                tag: 'figure.rich-figure',
                getAttrs: (figure) => {
                    const image = figure.querySelector('img[data-editor-image-id]');
                    return image && { id: image.dataset.editorImageId, alt: image.alt, caption: figure.querySelector('figcaption')?.textContent || '' };
                },
            }, { tag: 'img[data-editor-image-id]' }];
        },
        renderHTML({ node, HTMLAttributes }) {
            const { id, alt, width, height, class: className } = HTMLAttributes;
            const image = { src: addressOf(id), alt: alt || '', width, height, 'data-editor-image-id': id };
            const { caption } = node.attrs;
            return caption ? ['figure', { class: className.replace('rich-image', 'rich-figure') }, ['img', image], ['figcaption', caption]]
                : ['img', { ...image, class: className }];
        },
        addNodeView() {
            return (place) => pictureView(place, addressOf);
        },
    });
}

/** A site's video, kept as its id and played in that site's own player in a sandboxed frame. */
const videoNode = (name, idPattern, player, frame, options = '') => Node.create({
    name,
    group: 'block',
    atom: true,
    draggable: true,
    addAttributes() {
        return { videoId: { default: null, parseHTML: (element) => element.getAttribute('data-' + name + '-video') } };
    },
    parseHTML() {
        return [{ tag: 'div[data-' + name + '-video]' }];
    },
    renderHTML({ HTMLAttributes }) {
        const id = idPattern.test(HTMLAttributes.videoId || '') ? HTMLAttributes.videoId : '';
        return ['div', { class: 'editor-' + name, ['data-' + name + '-video']: id },
            ['iframe', { src: player + id + options, ...frame, sandbox: 'allow-scripts allow-same-origin allow-presentation allow-popups',
                allow: 'accelerometer; encrypted-media; gyroscope; picture-in-picture; fullscreen',
                referrerpolicy: 'strict-origin-when-cross-origin', allowfullscreen: 'true' }]];
    },
});
const Youtube = videoNode('youtube', YOUTUBE_ID, 'https://www.youtube-nocookie.com/embed/',
    { title: 'YouTube 동영상', width: '560', height: '315' });
const Tiktok = videoNode('tiktok', TIKTOK_ID, 'https://www.tiktok.com/player/v1/',
    { title: 'TikTok 동영상', width: '320', height: '569' }, '?loop=1');

/** The video id of a YouTube address (watch, youtu.be, shorts, embed, live), or null. */
export function youtubeId(address) {
    let url;
    try {
        url = new URL(address.trim());
    } catch (e) {
        return null;
    }
    const host = url.hostname.replace(/^(www|m|music)\./, '');
    let id = null;
    if (host === 'youtu.be') {
        id = url.pathname.slice(1).split('/')[0];
    } else if (host === 'youtube.com' || host === 'youtube-nocookie.com') {
        id = url.searchParams.get('v') || (url.pathname.match(/^\/(?:embed|shorts|live)\/([^/?#]+)/) || [])[1];
    }
    return id && YOUTUBE_ID.test(id) ? id : null;
}

/**
 * The TikTok video of an address: {id} from its full address, {short: true} for the one the phone app shares (it holds
 * no id, the server asks TikTok), or null.
 */
export function tiktokVideo(address) {
    let url;
    try {
        url = new URL(address);
    } catch (e) {
        return null;
    }
    const code = /^\/[A-Za-z0-9]{5,20}\/?$/;
    if (/^v[mt]\.tiktok\.com$/.test(url.hostname)) return code.test(url.pathname) ? { short: true } : null;
    if (!/^(?:www\.|m\.)?tiktok\.com$/.test(url.hostname)) return null;
    if (url.pathname.startsWith('/t/')) return code.test(url.pathname.slice(2)) ? { short: true } : null;
    const [, id] = url.pathname.match(/^\/@[\w.]{0,40}\/video\/(\d{1,25})\/?$/) || [];
    return id ? { id } : null;
}

/**
 * Starts the editor in the box. The host is given by the app only: {@code imageAddress(id)} is where a picture is shown
 * from, {@code pickImages()} is the image button (the app then calls {@code insertImage}), {@code turnImage(id, quarters)}
 * turns a picture clockwise (the app then calls {@code replaceImage}; without it there are no buttons for that),
 * {@code readVideo(address)} asks which video TikTok's short address is (the app then calls {@code insertVideo}).
 */
function start(box, host = null) {
    const form = box.closest('form');
    const allowed = new Set((box.dataset.features || '').split(',').filter(Boolean));
    const colors = (box.dataset.colors || '').split(',').filter(Boolean).map((pair) => pair.split(':'));
    const colorKeys = colors.map(([key]) => key);
    const has = (feature) => allowed.has(feature);
    // Where a form has more than one editor, each has its fields beside it.
    const fields = box.closest('[data-editor-fields]') || form;
    const docInput = fields.querySelector('input[name=contentDoc]');
    const textInput = fields.querySelector('textarea[name=content]');
    const notice = box.querySelector('.rich-notice');
    const surface = box.querySelector('.rich-surface');
    const toolbar = box.querySelector('.rich-toolbar');
    const tools = box.querySelector('.rich-tools');

    let toldAt = 0;
    /** Says under the tools, where it stays in sight, what did not work; an empty message takes that away. */
    function tell(message) {
        notice.textContent = message;
        notice.hidden = !message;
        toldAt = Date.now();
    }

    const extensions = [
        WriteAbove,
        WriteBelow,
        StarterKit.configure({
            bold: has('bold') ? {} : false,
            italic: has('italic') ? {} : false,
            underline: has('underline') ? {} : false,
            strike: has('strike') ? {} : false,
            code: has('code') ? {} : false,
            heading: has('heading') ? { levels: [2, 3] } : false,
            bulletList: has('bulletList') ? {} : false,
            orderedList: false, // below
            listItem: has('bulletList') || has('orderedList') ? {} : false,
            listKeymap: has('bulletList') || has('orderedList') ? {} : false,
            blockquote: has('blockquote') ? {} : false,
            codeBlock: has('codeBlock') ? {} : false,
            horizontalRule: has('horizontalRule') ? {} : false,
            link: has('link') ? {
                openOnClick: false,
                autolink: true,
                linkOnPaste: true,
                isAllowedUri: (url) => /^https?:\/\/[^\s<>"'`\\]+$/i.test(url),
                HTMLAttributes: { rel: 'nofollow ugc noopener noreferrer', target: '_blank' },
            } : false,
        }),
    ];
    // Without its own way with pasted text, which makes a numbered list of "2025. 3. 12 메인보드 교체".
    if (has('orderedList')) extensions.push(OrderedList.extend({ addProseMirrorPlugins: () => [] }));
    if (has('textAlign')) extensions.push(TextAlign);
    if (has('textColor')) extensions.push(textColor(colorKeys));
    const imageAddress = host ? host.imageAddress : (id) => (box.dataset.imageUrl || box.dataset.uploadUrl) + '/' + encodeURIComponent(id);
    if (has('image')) extensions.push(editorImage(imageAddress), ImageRow, Arriving);
    if (has('youtube')) extensions.push(Youtube);
    if (has('tiktok')) extensions.push(Tiktok);
    // Tables without merged cells or widths (the server keeps neither); the editor's own view sets sizes through CSSOM.
    if (has('table')) {
        extensions.push(TableKit.configure({ table: { resizable: false } }), TableSize.configure({
            onCut: () => tell(`표는 ${TABLE_MAX_ROWS}줄, ${TABLE_MAX_COLUMNS}칸까지 들어갑니다. 넘는 부분은 넣지 않았습니다.`),
        }));
    }
    if (has('highlight')) extensions.push(Highlight);
    if (has('taskList')) extensions.push(TaskList, TaskItem.configure({ a11y: { checkboxLabel: (node, checked) => (checked ? '완료: ' : '할 일: ') + (node.textContent || '빈 줄') } }));
    if (has('details')) {
        extensions.push(Details.configure({
            renderToggleButton: ({ element, isOpen }) => element.setAttribute('aria-label', isOpen ? '접기' : '펼치기'),
        }), DetailsSummary, DetailsContent);
    }

    /** What is sent and saved. */
    const documentNow = () => documentOf(editor.state);

    let content = null;
    try {
        content = docInput.value ? JSON.parse(docInput.value) : null;
    } catch (e) {
        content = null;
    }

    const sendButton = form.matches('[data-keep-post]') && form.querySelector('button[type=submit]');
    const picturesFor = pictureSender(box, toolbar, '로그인이 풀려 사진을 올리지 못했습니다.'
        + (sendButton ? ` ${sendButton.textContent.trim()}를 누르면 로그인한 뒤 쓰던 글로 돌아옵니다.` : ''));

    /** Pictures on their way: the form waits for them. */
    const underWay = new Set();
    function track(work) {
        const done = work.catch((e) => {
            console.error(e);
            tell('사진을 넣지 못했습니다. 다시 넣어 주세요.');
        }).finally(() => underWay.delete(done));
        underWay.add(done);
    }

    /** Sends the pictures and puts them in as they arrive, then says which ones were not taken. */
    async function addPictures(files, droppedAt) {
        const notTaken = [];
        await putInPictures(editor.view, files, { droppedAt, ...arriving(files, notTaken) });
        if (notTaken.length) tell(refusals(notTaken));
    }

    /** How the pictures go in; the ones that are refused are added to {@code notTaken}. */
    function arriving(files, notTaken) {
        const send = picturesFor(files);
        return {
            type: editor.schema.nodes.image,
            box: () => {
                const place = document.createElement('div');
                place.className = 'rich-arriving-one';
                place.append(icon('image'));
                return place;
            },
            send: async (file) => {
                const picture = await send(file);
                if (picture.refused) {
                    notTaken.push({ name: file.name, ...picture });
                    return null;
                }
                turns.set(String(picture.id), { file: picture.file, quarters: 0, pictures: [picture] });
                return imageNode(picture, file.name);
            },
        };
    }

    /** The pictures of the text that is about to be put in go where it has their marks. */
    function expectPictures(along, left) {
        const notTaken = [];
        editor.storage.arriving.pasting = {
            files: along,
            ...arriving([...along.values()], notTaken),
            done: (work) => track(work.then(() => {
                if (notTaken.length) tell([left, refusals(notTaken)].filter(Boolean).join('\n'));
            })),
        };
    }

    /** What is being pasted (office.js), while it is. */
    let pasting = null;
    let copiedAddress = null;
    function startPaste(clipboard) {
        // The app sends its pictures itself.
        pasting = clipboard ? copied(clipboard.getData('text/html'), clipboard.getData('text/rtf'), has('image') && !host) : null;
        // One picture alone is there as it is.
        if (pasting && !pasting.words && clipboard.files.length && pasting.files.size < 2) pasting = { ...pasting, page: null, files: new Map() };
        copiedAddress = clipboard && addressOf(clipboard);
        setTimeout(() => {
            pasting = null;
            copiedAddress = null;
        });
    }

    const imageNode = ({ id, width, height }, fileName) => editor.schema.nodes.image.create({
        id, alt: fileName.replace(/\.[^.]+$/, ''), width, height });

    // Per picture number: the picture it was turned from, by how many quarters, and that picture's copies by quarters.
    // Turning again starts from that picture (no loss adds up), and a turn made before is not uploaded again.
    const turns = new Map();
    let turning = false;

    /** Turns the selected picture by quarters (site-ui/photo-turn.js): uploaded as a new one and put in its place. */
    async function turnImage(quarters) {
        if (turning || !selectedImage()) return;
        const { attrs } = editor.state.selection.node;
        turning = true;
        tell('');
        try {
            let turn = turns.get(String(attrs.id));
            if (!turn) {
                // As it was uploaded; the text shows a copy as wide as the board.
                const answer = await fetch(imageAddress(attrs.id) + '?size=original');
                const picture = answer.ok ? await answer.blob() : null;
                turn = { file: picture && new File([picture], 'photo', { type: picture.type }), quarters: 0, pictures: [attrs] };
            }
            const wanted = (turn.quarters + quarters) % 4;
            let turned = turn.pictures[wanted];
            if (!turned) {
                if (turn.file && turn.file.type === 'image/gif') {
                    tell('GIF는 돌릴 수 없습니다.');
                    return;
                }
                const file = turn.file && await window.javaboardTurnPhoto(turn.file, wanted);
                if (!file) {
                    tell('사진을 돌리지 못했습니다.');
                    return;
                }
                turned = await picturesFor([file])(file);
                if (turned.refused) {
                    tell(turned.refused);
                    return;
                }
                turn.pictures[wanted] = turned;
            }
            turns.set(String(attrs.id), turn);
            turns.set(String(turned.id), { ...turn, quarters: wanted });
            replaceImage(attrs.id, turned);
        } catch (e) {
            tell('사진을 돌리지 못했습니다.');
        } finally {
            turning = false;
        }
    }

    /** Puts another picture in the place of the one with this number, the selected one first; it may have moved. */
    function replaceImage(id, { id: newId, width = null, height = null }) {
        const { doc, selection, tr } = editor.state;
        let at = selectedImage() && selection.node.attrs.id === id ? selection.from : null;
        const selected = at !== null;
        if (!selected) {
            doc.descendants((node, position) => {
                if (at === null && node.type.name === 'image' && node.attrs.id === id) at = position;
            });
        }
        if (at === null) return;
        tr.setNodeMarkup(at, null, { ...doc.nodeAt(at).attrs, id: newId, width, height });
        if (selected) tr.setSelection(NodeSelection.create(tr.doc, at));
        editor.view.dispatch(tr);
    }

    function selectedImage() {
        const { selection } = editor.state;
        return selection instanceof NodeSelection && selection.node.type.name === 'image';
    }

    /** What moves up and down: the selected picture, or the line it shares with others; the block it moves over. */
    function moving(step) {
        const { doc, selection } = editor.state;
        const { at, node } = rowOf(selection) || { at: selection.from, node: selection.node };
        return { at, node, beside: blockBeside(doc.resolve(at), node, step) };
    }

    /** The block before (-1) or after (1) the node at this position that it can be moved over; null when there is none. */
    function blockBeside($at, node, step) {
        const { parent } = $at;
        const index = $at.index();
        const place = step < 0 ? index - 1 : index + 2;
        if (place < 0 || place > parent.childCount || !parent.canReplaceWith(place, place, node.type)) return null;
        // Blank lines at the end are the end: the editor keeps one there, so every step below would add another.
        for (let next = index + 1; step > 0 && isBlank(parent.maybeChild(next)); next++) {
            if (next === parent.childCount - 1) return null;
        }
        return parent.child(index + step);
    }

    function moveImage(step) {
        const { at, node, beside } = moving(step);
        if (!beside) return;
        const { selection, tr } = editor.state;
        const place = at + step * beside.nodeSize;
        tr.delete(at, at + node.nodeSize).insert(place, node);
        editor.view.dispatch(tr.setSelection(NodeSelection.create(tr.doc, place + selection.from - at)).scrollIntoView());
        editor.view.focus();
    }

    function addFiles(files, droppedAt) {
        tell('');
        if (!has('image')) tell('이 게시판의 웹편집기에는 이미지를 넣을 수 없습니다.');
        else if (host) tell('사진은 이미지 버튼으로 넣어 주세요.');
        else track(addPictures(files, droppedAt));
    }

    function filesOf(transfer) {
        return transfer ? Array.from(transfer.files || []) : [];
    }

    const besideTools = {
        get top() { return parseFloat(getComputedStyle(tools).top) + tools.offsetHeight + 8; },
        right: 8, bottom: 8, left: 8,
    };

    const editor = new Editor({
        element: surface,
        extensions,
        content,
        injectCSS: false,
        // What is typed or pasted stays as it is ("64GB * 8장, 2TB * 4개", "-----"): formats come from the tools only. An
        // address still becomes a link.
        enableInputRules: false,
        enablePasteRules: ['link'],
        editorProps: {
            // The tools stay at the top of the window (rich.css): the cursor is scrolled to below them.
            scrollMargin: besideTools,
            scrollThreshold: besideTools,
            attributes: { class: 'rich-content rich-input', 'aria-label': '본문', role: 'textbox', 'aria-multiline': 'true' },
            clipboardTextParser: linesOf,
            transformPastedHTML: (html) => readable(html, pasting?.page, { h1: has('heading'), ol: has('orderedList'), ul: has('bulletList') }),
            transformPasted: (slice, view) => (copiedAddress ? linesOf(copiedAddress, view.state.selection.$from) : plainTables(slice)),
            handleDOMEvents: {
                paste: (view, event) => {
                    startPaste(event.clipboardData);
                    return false;
                },
            },
            handlePaste: (view, event) => {
                const files = filesOf(event.clipboardData);
                const { words = false, files: along = new Map(), missing = 0 } = pasting || {};
                // Excel and Word give a picture of the cells or words along with them.
                if (files.length && !words && !along.size) {
                    addFiles(files);
                    return true;
                }
                const left = missing && has('image') ? `붙여 넣은 글의 사진 ${missing}장은 들어가지 않았습니다. 이미지 버튼으로 넣어 주세요.` : '';
                tell(left);
                writeBelow(view);
                if (along.size) {
                    expectPictures(along, left);
                    return false;
                }
                return pasteVideo(view, event.clipboardData?.getData('text/plain').trim() || '');
            },
            handleDrop: (view, event, slice, moved) => {
                const files = moved ? [] : filesOf(event.dataTransfer);
                if (!files.length) return false;
                addFiles(files, view.posAtCoords({ left: event.clientX, top: event.clientY })?.pos);
                return true;
            },
        },
    });

    // Tab from the box before (the title) goes to the text, not through every tool. Shift+Tab from the text still
    // reaches the tools, so they can be used without a mouse.
    let tabbedIn = false;
    document.addEventListener('keydown', (event) => {
        tabbedIn = event.key === 'Tab' && !event.shiftKey && !box.contains(event.target);
    }, true);
    document.addEventListener('pointerdown', () => { tabbedIn = false; }, true);
    toolbar.addEventListener('focusin', () => {
        if (tabbedIn) editor.view.focus();
        tabbedIn = false;
    });

    const buttons = [];
    /** @param label a few letters or a mark */
    function button(label, title, run, isActive, parent = toolbar) {
        const element = document.createElement('button');
        element.type = 'button';
        element.className = 'rich-tool';
        element.append(label);
        element.title = title;
        element.setAttribute('aria-label', title);
        // A mouse click leaves the focus in the text, so the cursor and marks switched on or off stay as they are.
        element.addEventListener('mousedown', (event) => event.preventDefault());
        element.addEventListener('click', () => run());
        parent.appendChild(element);
        if (isActive) buttons.push([element, isActive]);
        return element;
    }
    /** A button of the toolbar; the key says which feature it is of ("undo" and "redo" are of none). */
    function tool(key, label, title, run, isActive) {
        const element = button(label, title, run, isActive);
        element.dataset.tool = key;
        return element;
    }
    const chain = () => editor.chain().focus();

    let asking = null;
    /**
     * Asks for an address in a small box under the pressed button (it stays under the tools, so a phone's keyboard does
     * not cover it). {@code answer(typed)} puts it in and returns nothing, or why it cannot (also as a promise): the box
     * then stays open and says so. {@code remove} adds a button that takes away what is there.
     */
    function ask(anchor, { label, value = '', placeholder = '', answer, remove }) {
        const again = asking && asking.anchor === anchor;
        if (asking) asking.close();
        if (again) return;
        const pop = document.createElement('div');
        pop.className = 'rich-ask';
        pop.setAttribute('role', 'dialog');
        pop.setAttribute('aria-label', label);
        const name = document.createElement('label');
        name.className = 'rich-ask-label';
        const input = document.createElement('input');
        input.className = 'rich-ask-input';
        input.type = 'text';
        input.inputMode = 'url';
        input.autocomplete = 'off';
        input.placeholder = placeholder;
        input.value = value;
        name.append(label, input);
        const problem = document.createElement('p');
        problem.className = 'rich-ask-problem';
        problem.setAttribute('role', 'alert');
        problem.hidden = true;
        const row = document.createElement('div');
        row.className = 'rich-ask-buttons';
        const action = (text, className, run) => {
            const element = document.createElement('button');
            element.type = 'button';
            element.className = 'rich-ask-button ' + className;
            element.textContent = text;
            element.addEventListener('click', run);
            row.append(element);
            return element;
        };
        if (remove) action('지우기', 'rich-ask-remove', () => { close(); remove(); });
        action('취소', '', () => { close(); editor.commands.focus(); });
        const put = action('넣기', 'rich-ask-put', submit);
        pop.append(name, problem, row);

        function say(message, waiting) {
            problem.textContent = message;
            problem.hidden = !message;
            problem.classList.toggle('is-waiting', Boolean(waiting));
            input.setAttribute('aria-invalid', String(Boolean(message) && !waiting));
        }
        async function submit() {
            if (put.disabled) return;
            const result = answer(input.value.trim());
            if (result instanceof Promise) {
                put.disabled = true;
                say('동영상을 찾는 중입니다…', true);
            }
            const message = await result;
            put.disabled = false;
            if (!pop.isConnected) return;
            if (message) {
                say(message);
                input.focus();
            } else {
                close();
            }
        }
        /** Under the button, inside the editor's width, its point at the button. */
        function place() {
            const around = tools.getBoundingClientRect();
            // Of a tool behind a phone's "더보기", which is closed by now, that button stands for it.
            const at = (anchor.offsetParent ? anchor : toolbar.lastElementChild).getBoundingClientRect();
            const middle = Math.min(Math.max(at.left + at.width / 2 - around.left, 18), around.width - 18);
            const left = Math.min(Math.max(middle - pop.offsetWidth / 2, 6), Math.max(around.width - pop.offsetWidth - 6, 6));
            pop.style.setProperty('--ask-top', at.bottom - around.top + 6 + 'px');
            pop.style.setProperty('--ask-left', left + 'px');
            pop.style.setProperty('--ask-point', middle - left + 'px');
        }
        // A phone's keyboard came up: the whole box, its buttons too, stays above it.
        const keyboard = () => pop.scrollIntoView({ block: 'nearest' });
        const outside = (event) => {
            if (!pop.contains(event.target) && !anchor.contains(event.target)) close();
        };
        function close() {
            pop.remove();
            anchor.setAttribute('aria-expanded', 'false');
            document.removeEventListener('pointerdown', outside, true);
            window.removeEventListener('resize', place);
            if (window.visualViewport) window.visualViewport.removeEventListener('resize', keyboard);
            toolbar.removeEventListener('scroll', place);
            asking = null;
        }
        pop.addEventListener('keydown', (event) => {
            if (event.key === 'Escape') {
                event.preventDefault();
                close();
                editor.commands.focus();
            } else if (event.key === 'Enter' && event.target === input && !event.isComposing) {
                // Not the post form's own submit.
                event.preventDefault();
                submit();
            }
        });
        // What is typed here is not the post's (its form's scripts listen for input).
        ['input', 'change'].forEach((type) => pop.addEventListener(type, (event) => event.stopPropagation()));
        input.addEventListener('input', () => say(''));
        tools.append(pop);
        place();
        document.addEventListener('pointerdown', outside, true);
        window.addEventListener('resize', place);
        if (window.visualViewport) window.visualViewport.addEventListener('resize', keyboard);
        toolbar.addEventListener('scroll', place);
        anchor.setAttribute('aria-expanded', 'true');
        asking = { anchor, close };
        input.focus();
        input.select();
    }
    /** A button that asks for an address: {@code question()} gives what {@link ask} takes. */
    function askButton(key, label, title, question, isActive) {
        const element = tool(key, label, title, () => ask(element, question()), isActive);
        element.setAttribute('aria-haspopup', 'dialog');
        element.setAttribute('aria-expanded', 'false');
    }

    if (has('bold')) tool('bold', 'B', '굵게', () => chain().toggleBold().run(), () => editor.isActive('bold'));
    if (has('italic')) tool('italic', 'I', '기울임', () => chain().toggleItalic().run(), () => editor.isActive('italic'));
    if (has('underline')) tool('underline', 'U', '밑줄', () => chain().toggleUnderline().run(), () => editor.isActive('underline'));
    if (has('strike')) tool('strike', 'S', '취소선', () => chain().toggleStrike().run(), () => editor.isActive('strike'));
    if (has('code')) tool('code', '</>', '코드(글자)', () => chain().toggleCode().run(), () => editor.isActive('code'));
    if (has('heading')) {
        tool('heading', icon('heading'), '큰 제목', () => chain().toggleHeading({ level: 2 }).run(), () => editor.isActive('heading', { level: 2 }));
        tool('heading', icon('subheading'), '작은 제목', () => chain().toggleHeading({ level: 3 }).run(), () => editor.isActive('heading', { level: 3 }));
    }
    if (has('bulletList')) tool('bulletList', icon('bulletList'), '글머리 목록', () => chain().toggleBulletList().run(), () => editor.isActive('bulletList'));
    if (has('orderedList')) tool('orderedList', icon('orderedList'), '번호 목록', () => chain().toggleOrderedList().run(), () => editor.isActive('orderedList'));
    if (has('taskList')) tool('taskList', icon('taskList'), '체크 목록', () => chain().toggleTaskList().run(), () => editor.isActive('taskList'));
    if (has('blockquote')) tool('blockquote', icon('quote'), '인용', () => chain().toggleBlockquote().run(), () => editor.isActive('blockquote'));
    if (has('codeBlock')) {
        tool('codeBlock', icon('codeBlock'), '코드 블록', () => joinLines(editor.view) || chain().toggleCodeBlock().run(), () => editor.isActive('codeBlock'));
    }
    if (has('details')) {
        tool('details', icon('details'), '접기 칸 (누르면 펼쳐짐)', () => {
            if (editor.isActive('details')) chain().unsetDetails().run();
            else if (chain().setDetails().run()) {
                // Open the new fold so its content can be written at once (folds start closed, as on the page).
                const { $from } = editor.state.selection;
                for (let depth = $from.depth; depth > 0; depth--) {
                    if ($from.node(depth).type.name !== 'details') continue;
                    const fold = editor.view.nodeDOM($from.before(depth));
                    if (fold && !fold.classList.contains('is-open')) fold.querySelector(':scope > button').click();
                    break;
                }
            }
        }, () => editor.isActive('details'));
    }
    if (has('horizontalRule')) tool('horizontalRule', '―', '구분선', () => chain().setHorizontalRule().run());
    if (has('textAlign')) {
        tool('textAlign', icon('alignLeft'), '왼쪽 정렬', () => chain().setTextAlign(null).run());
        tool('textAlign', icon('alignCenter'), '가운데 정렬', () => chain().setTextAlign('center').run(),
            () => editor.isActive({ textAlign: 'center' }));
        tool('textAlign', icon('alignRight'), '오른쪽 정렬', () => chain().setTextAlign('right').run(),
            () => editor.isActive({ textAlign: 'right' }));
    }
    if (has('highlight')) tool('highlight', icon('highlight'), '형광펜', () => chain().toggleHighlight().run(), () => editor.isActive('highlight'));
    if (has('textColor')) {
        const select = document.createElement('select');
        select.className = 'rich-color';
        select.dataset.tool = 'textColor';
        select.setAttribute('aria-label', '글자색');
        select.append(new Option('글자색', ''), new Option('기본색', 'none'),
            ...colors.map(([key, label]) => new Option(label, key)));
        select.addEventListener('change', () => {
            chain().setTextColor(select.value).run();
            select.value = '';
        });
        toolbar.appendChild(select);
    }
    if (has('link')) {
        askButton('link', icon('link'), '링크', () => {
            const current = editor.getAttributes('link').href || '';
            const unlink = () => chain().extendMarkRange('link').unsetLink().run();
            return {
                label: '링크 주소',
                value: current,
                placeholder: 'https://',
                remove: current ? unlink : null,
                answer: (address) => {
                    if (!address && current) unlink();
                    else if (!/^https?:\/\/[^\s<>"'`\\]+$/i.test(address)) return 'http:// 또는 https:// 로 시작하는 주소를 넣어 주세요.';
                    else chain().extendMarkRange('link').setLink({ href: address }).run();
                    return '';
                },
            };
        }, () => editor.isActive('link'));
    }
    /** A second row of tools, shown only while what they work on is selected (refresh). */
    function extraTools(label) {
        const row = document.createElement('div');
        row.className = 'rich-table-tools';
        row.setAttribute('role', 'toolbar');
        row.setAttribute('aria-label', label);
        row.hidden = true;
        const name = document.createElement('span');
        name.className = 'rich-table-tools-name';
        name.textContent = label;
        row.appendChild(name);
        toolbar.after(row);
        return row;
    }
    let tableTools = null;
    if (has('table')) {
        // The rows and columns of the table the cursor is in (the server keeps at most MAX_ROWS x MAX_COLUMNS).
        const tableSize = () => {
            const { $from } = editor.state.selection;
            for (let depth = $from.depth; depth > 0; depth--) {
                const node = $from.node(depth);
                if (node.type.name === 'table') {
                    const { height, width } = TableMap.get(node);
                    return { rows: height, columns: width };
                }
            }
            return null;
        };
        const addRow = (command) => () => {
            if ((tableSize() || { rows: 0 }).rows >= TABLE_MAX_ROWS) tell('표는 ' + TABLE_MAX_ROWS + '줄까지 만들 수 있습니다.');
            else chain()[command]().run();
        };
        const addColumn = (command) => () => {
            if ((tableSize() || { columns: 0 }).columns >= TABLE_MAX_COLUMNS) tell('표는 ' + TABLE_MAX_COLUMNS + '칸까지 만들 수 있습니다.');
            else chain()[command]().run();
        };
        tool('table', icon('table'), '표 넣기', () => {
            if (editor.isActive('table')) tell('표 안에는 표를 넣을 수 없습니다.');
            // After a selected picture or video, not in its place (inserting replaces the selection).
            else chain().setTextSelection(endOf(editor.state.selection)).insertTable({ rows: 3, cols: 3, withHeaderRow: true }).run();
        }, () => editor.isActive('table'));
        tableTools = extraTools('표');
        button('위에 줄', '위에 줄 넣기', addRow('addRowBefore'), null, tableTools);
        button('아래에 줄', '아래에 줄 넣기', addRow('addRowAfter'), null, tableTools);
        button('줄 지우기', '이 줄 지우기', () => chain().deleteRow().run(), null, tableTools);
        button('왼쪽에 칸', '왼쪽에 칸 넣기', addColumn('addColumnBefore'), null, tableTools);
        button('오른쪽에 칸', '오른쪽에 칸 넣기', addColumn('addColumnAfter'), null, tableTools);
        button('칸 지우기', '이 칸 지우기', () => chain().deleteColumn().run(), null, tableTools);
        button('첫 줄 머리글', '첫 줄을 머리글로', () => chain().toggleHeaderRow().run(), null, tableTools);
        button('표 지우기', '표 지우기', () => chain().deleteTable().run(), null, tableTools);
    }
    let photoTools = null;
    let moves = [];
    let besides = [];
    let alone = [];
    let inRow = [];
    let joinButton = null;
    let showCorners = null;
    if (has('image') && host) {
        tool('image', icon('image'), '이미지 넣기', () => host.pickImages());
    } else if (has('image')) {
        const picker = document.createElement('input');
        picker.type = 'file';
        picker.accept = IMAGE_TYPES;
        picker.multiple = true;
        picker.hidden = true;
        picker.addEventListener('change', () => {
            const files = Array.from(picker.files);
            picker.value = '';
            if (files.length) addFiles(files);
        });
        box.appendChild(picker);
        tool('image', icon('image'), '이미지 넣기 (PNG, JPEG, GIF, WebP)', () => picker.click());
    }
    if (has('image')) {
        photoTools = extraTools('사진');
        photoTools.classList.add('rich-photo-tools');
        const sizes = document.createElement('div');
        sizes.className = 'rich-photo-sizes';
        photoTools.append(sizes);
        // What a picture on its own has, and one beside others.
        alone = SIZES.map(([label, size]) => button(label, `${label} (글 폭의 ${size || 100}%)`, () => resize(editor.view, size),
            () => selectedImage() && editor.state.selection.node.attrs.size === size, sizes));
        joinButton = button('나란히', '다음 사진과 한 줄에 나란히 놓기 (세 장까지)', () => join(editor.view), null, sizes);
        alone.push(joinButton);
        inRow = [button('나란히 풀기', '나란히 놓은 사진을 다시 아래로 놓기', () => part(editor.view), null, sizes)];
        besides = [[-1, 'left', '왼쪽 사진과 자리 바꾸기'], [1, 'right', '오른쪽 사진과 자리 바꾸기']]
            .map(([step, name, title]) => [button(icon(name), title, () => moveBeside(editor.view, step), null, sizes), step]);
        inRow.push(...besides.map(([element]) => element));
        showCorners = corners(editor.view, surface);
        if (host ? host.turnImage : window.javaboardTurnPhoto) {
            const turn = (quarters) => () => (host ? host.turnImage(editor.state.selection.node.attrs.id, quarters) : track(turnImage(quarters)));
            button(icon('turnLeft'), '사진을 왼쪽으로 90도 돌리기', turn(3), null, photoTools);
            button(icon('turnRight'), '사진을 오른쪽으로 90도 돌리기', turn(1), null, photoTools);
        }
        moves = [[-1, 'up', '사진을 위로 옮기기'], [1, 'down', '사진을 아래로 옮기기']]
            .map(([step, name, title]) => [button(icon(name), title, () => moveImage(step), null, photoTools), step]);
        button(icon('trash'), '사진 지우기', () => chain().deleteSelection().run(), null, photoTools);
        button('위에 쓰기', '사진 위에 글 쓰기', () => writeAbove(editor.view, (rowOf(editor.state.selection) || { at: editor.state.selection.from }).at), null, photoTools);
    }
    function insertVideo(type, id) {
        tell('');
        putIn(editor.view, editor.schema.nodes[type].create({ videoId: id }));
    }

    /** The video of this address, of a site allowed here: {type, id}, {type, short: true} for TikTok's short one, or null. */
    function videoOf(address) {
        const youtube = has('youtube') && youtubeId(address);
        if (youtube) return { type: 'youtube', id: youtube };
        const tiktok = has('tiktok') && tiktokVideo(address);
        return tiktok ? { type: 'tiktok', ...tiktok } : null;
    }

    /** Asks the server which video is behind the short address TikTok's phone app shares: {id}, or {problem}. */
    async function findShortVideo(address) {
        try {
            const answer = await fetch(box.dataset.videoUrl + '?url=' + encodeURIComponent(address), { headers: { Accept: 'application/json' } });
            const result = await answer.json();
            return answer.ok ? { id: result.id } : { problem: result.detail || '틱톡 동영상을 찾지 못했습니다.' };
        } catch (e) {
            // No answer, or one that is not JSON.
            return { problem: '틱톡 동영상을 찾지 못했습니다. 잠시 후 다시 시도하세요.' };
        }
    }

    async function readShortVideo(address) {
        const { id, problem } = await findShortVideo(address);
        if (id) insertVideo('tiktok', id);
        return problem || '';
    }

    /** The pasted short address the app was asked about last. */
    let askedApp = null;
    /**
     * A video's address pasted alone on an empty line becomes the video. The address goes in first, as a link: undoing
     * brings it back, and it stays when TikTok's short one leads to no video.
     */
    function pasteVideo(view, address) {
        const { $from, empty } = view.state.selection;
        const video = !/\s/.test(address) && videoOf(address);
        if (!video || !empty || $from.depth !== 1 || !isBlank($from.parent)) return false;
        const { tr, schema } = view.state;
        const link = schema.marks.link;
        view.dispatch(closeHistory(tr.replaceSelectionWith(schema.text(address, link ? [link.create({ href: address })] : []), false)));
        if (video.id) showVideo(address, video.type, video.id);
        else if (!host) findShortVideo(address).then(({ id }) => id && showVideo(address, 'tiktok', id));
        else if (host.readVideo) {
            askedApp = address;
            host.readVideo(address);
        }
        return true;
    }

    /** Puts the video in the place of the line that holds only its address; false when that was changed meanwhile. */
    function showVideo(address, type, id) {
        const { view } = editor;
        let at = null;
        view.state.doc.forEach((line, position) => {
            if (at === null && line.type.name === 'paragraph' && line.textContent === address) at = position;
        });
        if (at === null) return false;
        view.dispatch(closeHistory(view.state.tr));
        putInPlaceOf(view, at, editor.schema.nodes[type].create({ videoId: id }));
        return true;
    }

    /** The app's answer to {@code readVideo}: in the place of the pasted address, or at the cursor when a button asked. */
    function insertFoundVideo(id) {
        const pasted = askedApp;
        askedApp = null;
        if (!pasted || !showVideo(pasted, 'tiktok', id)) insertVideo('tiktok', id);
    }

    /** Each site has its button; an address of the other one goes in too, when that one is allowed. */
    function videoButton(name, site) {
        askButton(name, logo(name), site + ' 동영상 넣기', () => ({
            label: site + ' 동영상 주소',
            placeholder: '공유 버튼으로 복사한 주소',
            answer: (typed) => {
                // A phone may share words around the address.
                const address = (typed.match(/https?:\/\/\S+/) || [typed])[0];
                const video = videoOf(address);
                if (video?.id) insertVideo(video.type, video.id);
                else if (video && !host) return readShortVideo(address);
                else if (video && host.readVideo) {
                    askedApp = null;
                    host.readVideo(address);
                } else if (video) return '짧은 틱톡 주소는 앱을 새 버전으로 올린 뒤 넣을 수 있습니다.';
                else return site + ' 동영상 주소가 아닙니다. 공유 버튼으로 복사한 주소를 넣어 주세요.';
                return '';
            },
        }));
    }
    if (has('youtube')) videoButton('youtube', '유튜브');
    if (has('tiktok')) videoButton('tiktok', '틱톡');
    tool('undo', icon('undo'), '실행 취소', () => chain().undo().run());
    tool('redo', icon('redo'), '다시 실행', () => chain().redo().run());

    // On a phone the chosen tools stand in one row, the others behind its last button.
    const markMore = phoneTools(tools, toolbar, (box.dataset.phoneTools || '').split(','));

    function refresh() {
        buttons.forEach(([element, isActive]) => element.setAttribute('aria-pressed', String(Boolean(isActive()))));
        markMore();
        if (tableTools) tableTools.hidden = !editor.isActive('table');
        if (photoTools) photoTools.hidden = !selectedImage();
        const { selection } = editor.state;
        const beside = selectedImage() && rowOf(selection);
        if (showCorners) showCorners(selectedImage() && !beside ? editor.view.nodeDOM(selection.from) : null);
        if (!selectedImage()) return;
        alone.forEach((element) => { element.hidden = Boolean(beside); });
        inRow.forEach((element) => { element.hidden = !beside; });
        joinButton.disabled = !canJoin(selection);
        moves.forEach(([element, step]) => { element.disabled = !moving(step).beside; });
        besides.forEach(([element, step]) => { element.disabled = !hasBeside(selection, step); });
    }
    editor.on('transaction', refresh);
    refresh();

    // The plain text the server checks against the length limit; kept in the hidden text box as the document changes
    // so the page's character count (site-ui/char-count.js, which listens for input on it) counts the same text.
    function syncText() {
        textInput.value = editor.getText({
            blockSeparator: '\n',
            textSerializers: { image: ({ node }) => (node.attrs.caption ? '[이미지] ' + node.attrs.caption : '[이미지]'), youtube: () => '[동영상]', tiktok: () => '[동영상]' },
        }).trim();
    }

    let counting = 0;
    editor.on('update', () => {
        // Read by now, and the writer has gone on; not while the form waits for the pictures (sendLater).
        if (!waiting && Date.now() - toldAt > TOLD_MS) tell('');
        if (!counting) {
            counting = window.requestAnimationFrame(() => {
                counting = 0;
                syncText();
                textInput.dispatchEvent(new Event('input'));
            });
        }
    });

    // The quote button's way into the document (site-ui/quote-button.js): the text goes in as a block quote after the
    // writer's words, or line by line where quotes are not allowed. Found again by its words, wherever it was moved to.
    textInput.javaboardQuote = (text) => {
        const paragraph = (line) => (line ? { type: 'paragraph', content: [{ type: 'text', text: line }] } : { type: 'paragraph' });
        // In a block quote its bar says what the line "----- 원글 -----" says in plain text.
        const lines = (has('blockquote') ? text.trim().replace(/^-----.*-----\n/, '') : text.trim()).split('\n');
        const nodes = has('blockquote') ? [{ type: 'blockquote', content: lines.map(paragraph) }] : lines.map(paragraph);
        const wanted = nodes.map((node) => editor.schema.nodeFromJSON(node));
        const same = (a, b) => a.type === b.type && a.textBetween(0, a.content.size, '\n') === b.textBetween(0, b.content.size, '\n');

        function isThere() {
            const { doc } = editor.state;
            for (let i = 0; i + wanted.length <= doc.childCount; i++) {
                if (wanted.every((node, n) => same(doc.child(i + n), node))) return true;
            }
            return false;
        }

        function put() {
            const { doc, tr } = editor.state;
            const end = doc.content.size;
            tr.insert(end, isBlank(doc.lastChild) ? wanted : [editor.schema.nodeFromJSON(paragraph('')), ...wanted]);
            tr.setSelection(Selection.near(tr.doc.resolve(end), -1)).setMeta('preventAutolink', true);
            editor.view.dispatch(tr.scrollIntoView());
            editor.view.focus();
        }

        return { has: isThere, put };
    };

    // The document as it is now, for a page that draws it before it is saved (admin/popups-ui/popup-preview.js).
    textInput.javaboardDoc = () => JSON.stringify(documentNow().toJSON());

    // Another document in its place, for a dialog that is opened for one thing after another (admin/boards-ui/
    // board-write-texts.js). Undo does not reach back to the one before. Text stands for a paragraph a line.
    textInput.javaboardOpen = (json, text = '') => {
        const lines = () => ({ type: 'doc', content: text.split('\n').map((line) => (line ? { type: 'paragraph', content: [{ type: 'text', text: line }] } : { type: 'paragraph' })) });
        const { schema, plugins } = editor.state;
        let doc;
        try {
            doc = schema.nodeFromJSON(json ? JSON.parse(json) : lines());
        } catch (e) {
            doc = schema.nodeFromJSON(lines()); // It has a tool that is not allowed any more.
        }
        editor.view.updateState(EditorState.create({ doc, plugins }));
        tell('');
        refresh();
        syncText();
        docInput.value = JSON.stringify(documentNow().toJSON());
    };

    let waiting = false;
    /** Sends the form once the pictures are in, unless one was not taken: the writer decides about that first. */
    async function sendLater(submitter) {
        if (waiting) return;
        waiting = true;
        tell('');
        const label = submitter?.textContent;
        if (submitter) {
            submitter.disabled = true;
            submitter.textContent = '사진 올리는 중…';
        }
        while (underWay.size) await Promise.all(underWay);
        if (submitter) {
            submitter.disabled = false;
            submitter.textContent = label;
        }
        waiting = false;
        if (notice.hidden) form.requestSubmit(submitter);
    }

    form.addEventListener('submit', (event) => {
        if (underWay.size) {
            event.preventDefault();
            // Nor by the page's own script on this form (popup-edit.js).
            event.stopImmediatePropagation();
            sendLater(event.submitter);
            return;
        }
        docInput.value = JSON.stringify(documentNow().toJSON());
        syncText();
    });
    box.classList.add('rich-ready');
    textInput.hidden = true;
    textInput.required = false;
    syncText();
    textInput.dispatchEvent(new Event('input'));
    return {
        editor,
        syncText,
        documentNow,
        htmlNow: () => getHTMLFromFragment(documentNow().content, editor.schema),
        insertImage: (id, fileName) => putIn(editor.view, imageNode({ id }, fileName)),
        replaceImage: (id, newId) => replaceImage(id, { id: newId }),
        insertVideo: insertFoundVideo,
    };
}

window.javaboardRichEditor = { start };
document.querySelectorAll('[data-rich-editor]').forEach((box) => start(box));
