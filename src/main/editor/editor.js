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
import { Editor, Extension, Mark, Node } from '@tiptap/core';
import { NodeSelection, Selection } from '@tiptap/pm/state';
import StarterKit from '@tiptap/starter-kit';
import { TableKit } from '@tiptap/extension-table';
import Highlight from '@tiptap/extension-highlight';
import { TaskList, TaskItem } from '@tiptap/extension-list';
import { Details, DetailsSummary, DetailsContent } from '@tiptap/extension-details';

const IMAGE_TYPES = ['image/png', 'image/jpeg', 'image/gif', 'image/webp'];
/** The largest table the server keeps (TableParts). */
const TABLE_MAX_ROWS = 30;
const TABLE_MAX_COLUMNS = 10;
const ALIGNMENTS = ['center', 'right', 'justify'];
const YOUTUBE_ID = /^[A-Za-z0-9_-]{11}$/;
const TIKTOK_ID = /^\d{1,25}$/;
/** The sites' marks on their buttons (24 by 24, from Simple Icons, CC0). */
const LOGOS = {
    youtube: 'M23.498 6.186a3.016 3.016 0 0 0-2.122-2.136C19.505 3.545 12 3.545 12 3.545s-7.505 0-9.377.505A3.017 3.017 0 0 0 .502 6.186C0 8.07 0 12 0 12s0 3.93.502 5.814a3.016 3.016 0 0 0 2.122 2.136c1.871.505 9.376.505 9.376.505s7.505 0 9.377-.505a3.015 3.015 0 0 0 2.122-2.136C24 15.93 24 12 24 12s0-3.93-.502-5.814zM9.545 15.568V8.432L15.818 12l-6.273 3.568z',
    tiktok: 'M12.525.02c1.31-.02 2.61-.01 3.91-.02.08 1.53.63 3.09 1.75 4.17 1.12 1.11 2.7 1.62 4.24 1.79v4.03c-1.44-.05-2.89-.35-4.2-.97-.57-.26-1.1-.59-1.62-.93-.01 2.92.01 5.84-.02 8.75-.08 1.4-.54 2.79-1.35 3.94-1.31 1.92-3.58 3.17-5.91 3.21-1.43.08-2.86-.31-4.08-1.03-2.02-1.19-3.44-3.37-3.65-5.71-.02-.5-.03-1-.01-1.49.18-1.9 1.12-3.72 2.58-4.96 1.66-1.44 3.98-2.13 6.15-1.72.02 1.48-.04 2.96-.04 4.44-.99-.32-2.15-.23-3.02.37-.63.41-1.11 1.04-1.36 1.75-.21.51-.15 1.07-.14 1.61.24 1.64 1.82 3.02 3.5 2.87 1.12-.01 2.19-.66 2.77-1.61.19-.33.4-.67.41-1.06.1-1.79.06-3.57.07-5.36.01-4.03-.01-8.05.02-12.07z',
};

/** The tools' own marks (24 by 24 lines, from Lucide, ISC). */
const ICONS = {
    heading: 'M4 12h8M4 18V6M12 18V6M21 18h-4c0-4 4-3 4-6 0-1.5-2-2.5-4-1',
    subheading: 'M4 12h8M4 18V6M12 18V6M17.5 10.5c1.7-1 3.5 0 3.5 1.5a2 2 0 0 1-2 2M17 17.5c2 1.5 4 .3 4-1.5a2 2 0 0 0-2-2',
    bulletList: 'M3 5h.01M3 12h.01M3 19h.01M8 5h13M8 12h13M8 19h13',
    orderedList: 'M11 5h10M11 12h10M11 19h10M4 4h1v5M4 9h2M6.5 20H3.4c0-1 2.6-1.925 2.6-3.5a1.5 1.5 0 0 0-2.6-1.02',
    taskList: 'M13 5h8M13 12h8M13 19h8M3 17l2 2 4-4M3 7l2 2 4-4',
    quote: 'M17 5H3M21 12H8M21 19H8M3 12v7',
    codeBlock: 'M10 9l-3 3 3 3M14 15l3-3-3-3M5 3h14a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2h-14a2 2 0 0 1-2-2v-14a2 2 0 0 1 2-2z',
    details: 'M10 5h11M10 12h11M10 19h11M3 10l3-3-3-3M3 20l3-3-3-3',
    alignLeft: 'M21 5H3M15 12H3M17 19H3',
    alignCenter: 'M21 5H3M17 12H7M19 19H5',
    alignRight: 'M21 5H3M21 12H9M21 19H7',
    highlight: 'M9 11l-6 6v3h9l3-3M22 12l-4.6 4.6a2 2 0 0 1-2.8 0l-5.2-5.2a2 2 0 0 1 0-2.8L14 4',
    link: 'M11 6l1.5-1.5a5 5 0 0 1 8.415 3.51A5 5 0 0 1 19.5 11.5L18 13M13 18l-1.5 1.5a5 5 0 0 1-8.415-3.51A5 5 0 0 1 4.5 12.5L6 11M9 15l6-6',
    table: 'M12 3v18M5 3h14a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2h-14a2 2 0 0 1-2-2v-14a2 2 0 0 1 2-2zM3 9h18M3 15h18',
    image: 'M5 3h14a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2h-14a2 2 0 0 1-2-2v-14a2 2 0 0 1 2-2zM7 9a2 2 0 1 0 4 0a2 2 0 1 0-4 0M21 15l-3.086-3.086a2 2 0 0 0-2.828 0L6 21',
    undo: 'M9 14 4 9l5-5M4 9h10.5a5.5 5.5 0 0 1 5.5 5.5 5.5 5.5 0 0 1-5.5 5.5H11',
    redo: 'M15 14l5-5-5-5M20 9H9.5A5.5 5.5 0 0 0 4 14.5 5.5 5.5 0 0 0 9.5 20H13',
};

/** Alignment of paragraphs and headings, written as a class (text-align-center). */
const TextAlign = Extension.create({
    name: 'textAlign',
    addGlobalAttributes() {
        return [{
            types: ['paragraph', 'heading'],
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
            setTextAlign: (value) => ({ commands }) => {
                const align = ALIGNMENTS.includes(value) ? value : null;
                return ['paragraph', 'heading'].map((type) => commands.updateAttributes(type, { textAlign: align })).some(Boolean);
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
            };
        },
        parseHTML() {
            return [{ tag: 'img[data-editor-image-id]' }];
        },
        renderHTML({ HTMLAttributes }) {
            return ['img', { src: addressOf(HTMLAttributes.id), alt: HTMLAttributes.alt || '',
                'data-editor-image-id': HTMLAttributes.id, class: 'rich-image' }];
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

/** A mark for a button; the button's name says what it does. */
function mark(shape, className) {
    const svg = document.createElementNS('http://www.w3.org/2000/svg', 'svg');
    svg.setAttribute('viewBox', '0 0 24 24');
    svg.setAttribute('class', className);
    svg.setAttribute('aria-hidden', 'true');
    const path = document.createElementNS('http://www.w3.org/2000/svg', 'path');
    path.setAttribute('d', shape);
    svg.append(path);
    return svg;
}
const icon = (name) => mark(ICONS[name], 'rich-icon');
const logo = (name) => mark(LOGOS[name], 'rich-logo rich-logo-' + name);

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
    const docInput = form.querySelector('input[name=contentDoc]');
    const textInput = form.querySelector('textarea[name=content]');
    const notice = box.querySelector('.rich-notice');
    const surface = box.querySelector('.rich-surface');
    const toolbar = box.querySelector('.rich-toolbar');
    const tools = box.querySelector('.rich-tools');
    const maxBytes = Number(box.dataset.imageMaxBytes || 0);

    function tell(message) {
        notice.textContent = message;
        notice.hidden = false;
        window.alert(message);
    }

    const extensions = [
        StarterKit.configure({
            bold: has('bold') ? {} : false,
            italic: has('italic') ? {} : false,
            underline: has('underline') ? {} : false,
            strike: has('strike') ? {} : false,
            code: has('code') ? {} : false,
            heading: has('heading') ? { levels: [2, 3] } : false,
            bulletList: has('bulletList') ? {} : false,
            orderedList: has('orderedList') ? {} : false,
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
    if (has('textAlign')) extensions.push(TextAlign);
    if (has('textColor')) extensions.push(textColor(colorKeys));
    const imageAddress = host ? host.imageAddress : (id) => box.dataset.uploadUrl + '/' + encodeURIComponent(id);
    if (has('image')) extensions.push(editorImage(imageAddress));
    if (has('youtube')) extensions.push(Youtube);
    if (has('tiktok')) extensions.push(Tiktok);
    // Tables without merged cells or widths (the server keeps neither); the editor's own view sets sizes through CSSOM.
    if (has('table')) extensions.push(TableKit.configure({ table: { resizable: false } }));
    if (has('highlight')) extensions.push(Highlight);
    if (has('taskList')) extensions.push(TaskList, TaskItem.configure({ a11y: { checkboxLabel: (node, checked) => (checked ? '완료: ' : '할 일: ') + (node.textContent || '빈 줄') } }));
    if (has('details')) {
        extensions.push(Details.configure({
            renderToggleButton: ({ element, isOpen }) => element.setAttribute('aria-label', isOpen ? '접기' : '펼치기'),
        }), DetailsSummary, DetailsContent);
    }

    let content = null;
    try {
        content = docInput.value ? JSON.parse(docInput.value) : null;
    } catch (e) {
        content = null;
    }

    async function upload(file) {
        const id = await send(file);
        if (id === null) return;
        turns.set(String(id), { file, quarters: 0, ids: [id] });
        insertImage(id, file.name);
    }

    /** Uploads the picture; its number, or null after saying why not. */
    async function send(file) {
        if (!IMAGE_TYPES.includes(file.type)) {
            tell(file.name + ': 이미지 파일(PNG, JPEG, GIF, WebP)만 넣을 수 있습니다.');
            return null;
        }
        if (maxBytes && file.size > maxBytes) {
            tell(file.name + ': 이미지는 ' + box.dataset.imageMaxSize + '까지 넣을 수 있습니다.');
            return null;
        }
        const body = new FormData();
        body.append('file', file);
        body.append('_csrf', form.querySelector('input[name=_csrf]').value);
        // Sent with a progress toast at the editor's toolbar (site-ui/upload-progress.js).
        let answer;
        try {
            answer = await window.javaboardUpload(box.dataset.uploadUrl, body, toolbar,
                { Accept: 'application/json' });
        } catch (e) {
            tell('이미지를 올리지 못했습니다. 잠시 후 다시 시도하세요.');
            return null;
        }
        let result = {};
        try {
            result = JSON.parse(answer.text);
        } catch (e) {
            // A 413 from the web server in front (nginx) has no JSON detail.
        }
        if (answer.status < 200 || answer.status >= 300) {
            tell(result.detail || (answer.status === 413 ? file.name + ': 파일이 너무 큽니다.' : '이미지를 올리지 못했습니다.'));
            return null;
        }
        return result.id;
    }

    // Per picture number: the picture it was turned from, by how many quarters, and the numbers of its turned copies.
    // Turning again starts from that picture (no loss adds up), and a turn made before is not uploaded again.
    const turns = new Map();
    let turning = false;

    /** Turns the selected picture by quarters (site-ui/photo-turn.js): uploaded as a new one and put in its place. */
    async function turnImage(quarters) {
        const { selection } = editor.state;
        if (turning || !selectedImage()) return;
        const { id } = selection.node.attrs;
        turning = true;
        try {
            let turn = turns.get(String(id));
            if (!turn) {
                const answer = await fetch(imageAddress(id));
                const picture = answer.ok ? await answer.blob() : null;
                turn = { file: picture && new File([picture], 'photo', { type: picture.type }), quarters: 0, ids: [id] };
            }
            const wanted = (turn.quarters + quarters) % 4;
            let turnedId = turn.ids[wanted];
            if (turnedId === undefined) {
                if (turn.file && turn.file.type === 'image/gif') {
                    tell('GIF는 돌릴 수 없습니다.');
                    return;
                }
                const turned = turn.file && await window.javaboardTurnPhoto(turn.file, wanted, maxBytes);
                if (!turned) {
                    tell('사진을 돌리지 못했습니다.');
                    return;
                }
                turnedId = await send(turned);
                if (turnedId === null) return;
                turn.ids[wanted] = turnedId;
            }
            turns.set(String(id), turn);
            turns.set(String(turnedId), { ...turn, quarters: wanted });
            replaceImage(id, turnedId);
        } catch (e) {
            tell('사진을 돌리지 못했습니다.');
        } finally {
            turning = false;
        }
    }

    /** Puts another picture in the place of the one with this number, the selected one first; it may have moved. */
    function replaceImage(id, newId) {
        const { doc, selection, tr } = editor.state;
        let at = selectedImage() && selection.node.attrs.id === id ? selection.from : null;
        const selected = at !== null;
        if (!selected) {
            doc.descendants((node, position) => {
                if (at === null && node.type.name === 'image' && node.attrs.id === id) at = position;
            });
        }
        if (at === null) return;
        tr.setNodeMarkup(at, null, { ...doc.nodeAt(at).attrs, id: newId });
        if (selected) tr.setSelection(NodeSelection.create(tr.doc, at));
        editor.view.dispatch(tr);
    }

    function selectedImage() {
        const { selection } = editor.state;
        return selection instanceof NodeSelection && selection.node.type.name === 'image';
    }

    function insertImage(id, fileName) {
        editor.chain().focus().insertContent({ type: 'image', attrs: { id, alt: fileName.replace(/\.[^.]+$/, '') } }).run();
    }

    function addFiles(files) {
        if (!has('image')) tell('이 게시판의 웹편집기에는 이미지를 넣을 수 없습니다.');
        else if (host) tell('사진은 이미지 버튼으로 넣어 주세요.');
        else files.forEach(upload);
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
        editorProps: {
            // The tools stay at the top of the window (rich.css): the cursor is scrolled to below them.
            scrollMargin: besideTools,
            scrollThreshold: besideTools,
            attributes: { class: 'rich-content rich-input', 'aria-label': '본문', role: 'textbox', 'aria-multiline': 'true' },
            handlePaste: (view, event) => {
                const files = filesOf(event.clipboardData);
                if (!files.length) return false;
                addFiles(files);
                return true;
            },
            handleDrop: (view, event, slice, moved) => {
                const files = moved ? [] : filesOf(event.dataTransfer);
                if (!files.length) return false;
                addFiles(files);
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
            const at = anchor.getBoundingClientRect();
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
    function askButton(label, title, question, isActive) {
        const element = button(label, title, () => ask(element, question()), isActive);
        element.setAttribute('aria-haspopup', 'dialog');
        element.setAttribute('aria-expanded', 'false');
    }

    if (has('bold')) button('B', '굵게', () => chain().toggleBold().run(), () => editor.isActive('bold'));
    if (has('italic')) button('I', '기울임', () => chain().toggleItalic().run(), () => editor.isActive('italic'));
    if (has('underline')) button('U', '밑줄', () => chain().toggleUnderline().run(), () => editor.isActive('underline'));
    if (has('strike')) button('S', '취소선', () => chain().toggleStrike().run(), () => editor.isActive('strike'));
    if (has('code')) button('</>', '코드(글자)', () => chain().toggleCode().run(), () => editor.isActive('code'));
    if (has('heading')) {
        button(icon('heading'), '큰 제목', () => chain().toggleHeading({ level: 2 }).run(), () => editor.isActive('heading', { level: 2 }));
        button(icon('subheading'), '작은 제목', () => chain().toggleHeading({ level: 3 }).run(), () => editor.isActive('heading', { level: 3 }));
    }
    if (has('bulletList')) button(icon('bulletList'), '글머리 목록', () => chain().toggleBulletList().run(), () => editor.isActive('bulletList'));
    if (has('orderedList')) button(icon('orderedList'), '번호 목록', () => chain().toggleOrderedList().run(), () => editor.isActive('orderedList'));
    if (has('taskList')) button(icon('taskList'), '체크 목록', () => chain().toggleTaskList().run(), () => editor.isActive('taskList'));
    if (has('blockquote')) button(icon('quote'), '인용', () => chain().toggleBlockquote().run(), () => editor.isActive('blockquote'));
    if (has('codeBlock')) button(icon('codeBlock'), '코드 블록', () => chain().toggleCodeBlock().run(), () => editor.isActive('codeBlock'));
    if (has('details')) {
        button(icon('details'), '접기 칸 (누르면 펼쳐짐)', () => {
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
    if (has('horizontalRule')) button('―', '구분선', () => chain().setHorizontalRule().run());
    if (has('textAlign')) {
        button(icon('alignLeft'), '왼쪽 정렬', () => chain().setTextAlign(null).run());
        button(icon('alignCenter'), '가운데 정렬', () => chain().setTextAlign('center').run(),
            () => editor.isActive({ textAlign: 'center' }));
        button(icon('alignRight'), '오른쪽 정렬', () => chain().setTextAlign('right').run(),
            () => editor.isActive({ textAlign: 'right' }));
    }
    if (has('highlight')) button(icon('highlight'), '형광펜', () => chain().toggleHighlight().run(), () => editor.isActive('highlight'));
    if (has('textColor')) {
        const select = document.createElement('select');
        select.className = 'rich-color';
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
        askButton(icon('link'), '링크', () => {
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
                if (node.type.name === 'table') return { rows: node.childCount, columns: node.firstChild ? node.firstChild.childCount : 0 };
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
        button(icon('table'), '표 넣기', () => {
            if (editor.isActive('table')) tell('표 안에는 표를 넣을 수 없습니다.');
            // After a selected picture or video, not in its place (inserting replaces the selection).
            else chain().setTextSelection(editor.state.selection.to).insertTable({ rows: 3, cols: 3, withHeaderRow: true }).run();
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
    if (has('image') && host) {
        button(icon('image'), '이미지 넣기', () => host.pickImages());
    } else if (has('image')) {
        const picker = document.createElement('input');
        picker.type = 'file';
        picker.accept = IMAGE_TYPES.join(',');
        picker.multiple = true;
        picker.hidden = true;
        picker.addEventListener('change', () => {
            Array.from(picker.files).forEach(upload);
            picker.value = '';
        });
        box.appendChild(picker);
        button(icon('image'), '이미지 넣기 (PNG, JPEG, GIF, WebP)', () => picker.click());
    }
    if (has('image') && (host ? host.turnImage : window.javaboardTurnPhoto)) {
        photoTools = extraTools('사진 돌리기');
        const turn = (quarters) => () => (host ? host.turnImage(editor.state.selection.node.attrs.id, quarters) : turnImage(quarters));
        button('↺ 왼쪽', '사진을 왼쪽으로 90도 돌리기', turn(3), null, photoTools);
        button('↻ 오른쪽', '사진을 오른쪽으로 90도 돌리기', turn(1), null, photoTools);
    }
    function insertVideo(type, id) {
        notice.hidden = true;
        chain().insertContent({ type, attrs: { videoId: id } }).run();
    }

    /**
     * Puts in the video behind the short address TikTok's phone app shares, asked of the server (by the app itself
     * there, which then says what went wrong); returns why not, or ''.
     */
    async function readShortVideo(address) {
        try {
            const answer = await fetch(box.dataset.videoUrl + '?url=' + encodeURIComponent(address), { headers: { Accept: 'application/json' } });
            const result = await answer.json();
            if (!answer.ok) return result.detail || '틱톡 동영상을 찾지 못했습니다.';
            insertVideo('tiktok', result.id);
            return '';
        } catch (e) {
            // No answer, or one that is not JSON.
            return '틱톡 동영상을 찾지 못했습니다. 잠시 후 다시 시도하세요.';
        }
    }

    /** Each site has its button; an address of the other one goes in too, when that one is allowed. */
    function videoButton(name, site) {
        askButton(logo(name), site + ' 동영상 넣기', () => ({
            label: site + ' 동영상 주소',
            placeholder: '공유 버튼으로 복사한 주소',
            answer: (typed) => {
                // A phone may share words around the address.
                const address = (typed.match(/https?:\/\/\S+/) || [typed])[0];
                const youtube = has('youtube') && youtubeId(address);
                const tiktok = has('tiktok') && tiktokVideo(address);
                if (youtube) insertVideo('youtube', youtube);
                else if (tiktok && tiktok.id) insertVideo('tiktok', tiktok.id);
                else if (tiktok && !host) return readShortVideo(address);
                else if (tiktok && host.readVideo) host.readVideo(address);
                else if (tiktok) return '짧은 틱톡 주소는 앱을 새 버전으로 올린 뒤 넣을 수 있습니다.';
                else return site + ' 동영상 주소가 아닙니다. 공유 버튼으로 복사한 주소를 넣어 주세요.';
                return '';
            },
        }));
    }
    if (has('youtube')) videoButton('youtube', '유튜브');
    if (has('tiktok')) videoButton('tiktok', '틱톡');
    button(icon('undo'), '실행 취소', () => chain().undo().run());
    button(icon('redo'), '다시 실행', () => chain().redo().run());

    function refresh() {
        buttons.forEach(([element, isActive]) => element.setAttribute('aria-pressed', String(Boolean(isActive()))));
        if (tableTools) tableTools.hidden = !editor.isActive('table');
        if (photoTools) photoTools.hidden = !selectedImage();
    }
    editor.on('transaction', refresh);
    refresh();

    // The plain text the server checks against the length limit; kept in the hidden text box as the document changes
    // so the page's character count (site-ui/char-count.js, which listens for input on it) counts the same text.
    function syncText() {
        textInput.value = editor.getText({
            blockSeparator: '\n',
            textSerializers: { image: () => '[이미지]', youtube: () => '[동영상]', tiktok: () => '[동영상]' },
        }).trim();
    }

    let counting = 0;
    editor.on('update', () => {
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
        // In a block quote its bar says what "----- 원글 -----" and the blank line under the heading say in plain text.
        const lines = (has('blockquote') ? text.trim().replace(/^-----.*-----\n/, '').replace('\n\n', '\n') : text.trim()).split('\n');
        const nodes = has('blockquote') ? [{ type: 'blockquote', content: lines.map(paragraph) }] : lines.map(paragraph);
        const wanted = nodes.map((node) => editor.schema.nodeFromJSON(node));
        const same = (a, b) => a.type === b.type && a.textBetween(0, a.content.size, '\n') === b.textBetween(0, b.content.size, '\n');
        const isBlank = (node) => node.type.name === 'paragraph' && !node.content.size;

        /** Where the quote is in the document, or null. */
        function find() {
            const { doc } = editor.state;
            let from = 0;
            for (let i = 0; i + wanted.length <= doc.childCount; from += doc.child(i).nodeSize, i++) {
                if (wanted.every((node, n) => same(doc.child(i + n), node))) {
                    return { from, to: from + wanted.reduce((size, node, n) => size + doc.child(i + n).nodeSize, 0), index: i };
                }
            }
            return null;
        }

        function toggle() {
            const found = find();
            const { doc, tr } = editor.state;
            let end = found ? found.from : doc.content.size;
            if (found) {
                const before = found.index > 1 ? doc.child(found.index - 1) : null;
                if (before && isBlank(before)) end -= before.nodeSize;
                tr.delete(end, found.to);
            } else {
                tr.insert(end, isBlank(doc.lastChild) ? wanted : [editor.schema.nodeFromJSON(paragraph('')), ...wanted]);
            }
            tr.setSelection(Selection.near(tr.doc.resolve(Math.min(end, tr.doc.content.size)), -1)).setMeta('preventAutolink', true);
            editor.view.dispatch(tr.scrollIntoView());
            editor.view.focus();
        }

        return { has: () => find() !== null, toggle };
    };

    form.addEventListener('submit', () => {
        docInput.value = JSON.stringify(editor.getJSON());
        syncText();
    });
    box.classList.add('rich-ready');
    textInput.hidden = true;
    textInput.required = false;
    syncText();
    textInput.dispatchEvent(new Event('input'));
    return { editor, insertImage, replaceImage, insertVideo: (id) => insertVideo('tiktok', id), syncText };
}

window.javaboardRichEditor = { start };
document.querySelectorAll('[data-rich-editor]').forEach((box) => start(box));
