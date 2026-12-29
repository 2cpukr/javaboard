// What Word and other programs copy, made into HTML the editor knows: Word's lists are lines with a mark written before
// them, its largest heading is one this editor has not, and its pictures come apart from the text (rtf.js).
import { rtfPictures } from './rtf.js';
import { TABLE_MAX_COLUMNS } from './paste.js';

/** Where a picture goes in the text until it is there, as {@code MARK + number + MARK} (a character no text has). */
const MARK = '\uE0FF';
export const PLACES = new RegExp(MARK + '(\\d+)' + MARK, 'g');

/** Lists in lists deeper than this stay at this depth (the server keeps 20 nodes in each other). */
const DEEPEST = 5;
const NUMBERED = /^[([]?(\d{1,5}|[a-z]{1,6}|[가-힣])[.)\]]$/i;
const CIRCLED = /^[\u2460-\u2473\u3260-\u327B]$/;
/** Marks Word's fonts draw as shapes, in letters of their own or of the alphabet ("l" is a disc in Wingdings). */
const SHAPE = /^[^\d()[\].]$/;

/** A mark before a line of a list that is a picture itself. */
const isMark = (image) => Boolean(image.closest('[style*="mso-list:ignore" i]'));
const isFile = (image) => /^file:/i.test(image.getAttribute('src') || '');
/** Not the small marks between words. */
const isPicture = (image) => !(parseInt(image.getAttribute('width'), 10) <= 32);
const isHidden = (element) => /(?:^|;)\s*(?:display:\s*none|mso-hide:\s*all)/i.test(element.getAttribute('style') || '');

/** Leaves out the rows and columns that are hidden in the sheet (Excel copies them along); merged cells shrink by them. */
function withoutHidden(table) {
    const rows = [...table.rows];
    const columns = [...table.querySelectorAll(':scope > col, :scope > colgroup > col')]
        .flatMap((column) => Array(Math.min(column.span, 1000)).fill(isHidden(column)));
    const hidden = rows.map(isHidden);
    if (!columns.includes(true) && !hidden.includes(true)) return;
    const taken = rows.map(() => []);
    const kept = rows.map(() => []);
    rows.forEach((row, r) => {
        let c = 0;
        for (const cell of [...row.cells]) {
            while (taken[r][c]) c++;
            const { colSpan } = cell;
            const under = Array.from({ length: Math.min(cell.rowSpan || rows.length, rows.length - r) }, (_, i) => r + i);
            for (const below of under) for (let i = 0; i < colSpan; i++) taken[below][c + i] = true;
            const seen = under.filter((below) => !hidden[below]);
            const wide = Array.from({ length: colSpan }, (_, i) => columns[c + i]).filter((gone) => !gone).length;
            cell.remove();
            if (seen.length && wide) {
                cell.colSpan = wide;
                cell.rowSpan = seen.length;
                kept[seen[0]][c] = cell;
            }
            c += colSpan;
        }
    });
    rows.forEach((row, r) => (hidden[r] ? row.remove() : row.append(...kept[r].filter(Boolean))));
}

/** What a style says as tags: the page's rules (Content-Security-Policy) keep pasted styles from doing so themselves. */
function tagged(element, style) {
    const lines = style.textDecorationLine || style.textDecoration;
    const tags = [
        parseInt(style.fontWeight, 10) >= 600 || style.fontWeight === 'bold' ? 'b' : '',
        style.fontStyle === 'italic' ? 'i' : '',
        // A link is not underlined by its writer.
        lines.includes('underline') && !element.querySelector('a') ? 'u' : '',
        lines.includes('line-through') ? 's' : '',
    ];
    tags.filter(Boolean).forEach((tag) => {
        const wrapped = element.ownerDocument.createElement(tag);
        wrapped.append(...element.childNodes);
        element.append(wrapped);
    });
    if (/^(right|center|left)$/.test(style.textAlign) && element.matches('td, th')) element.setAttribute('align', style.textAlign);
}

/** The cells' looks: Excel writes them as rules for classes of its own, Google's sheets into every cell. */
function tagCells(page) {
    if (!page.querySelector('table')) return;
    const { style } = document.createElement('span');
    page.querySelectorAll('td[style], th[style]').forEach((cell) => {
        style.cssText = cell.getAttribute('style');
        tagged(cell, style);
    });
    try {
        const sheet = new CSSStyleSheet();
        sheet.replaceSync([...page.querySelectorAll('style')].map(({ textContent }) => textContent.replace(/<!--|-->/g, '')).join('\n'));
        for (const rule of sheet.cssRules) {
            if (/^\.(xl|font)\d+$/.test(rule.selectorText || '')) {
                page.querySelectorAll(`table ${rule.selectorText}`).forEach((element) => tagged(element, rule.style));
            }
        }
    } catch (e) {
        // An older browser: the words come without their looks.
    }
}

/** The HTML as a page, without what its program does not show. */
function parse(html) {
    const page = new DOMParser().parseFromString(html, 'text/html');
    page.querySelectorAll('table').forEach(withoutHidden);
    page.body.querySelectorAll('[style]').forEach((element) => { if (isHidden(element) && !element.matches('col')) element.remove(); });
    return page;
}

/** A picture written into its address. */
function written(address) {
    const [, type, digits] = address.match(/^data:(image\/(?:png|jpeg|gif|webp));base64,([a-z0-9+/=\s]+)$/i) || [];
    if (!type) return null;
    try {
        return new File([Uint8Array.from(atob(digits), (char) => char.charCodeAt(0))], 'image.' + type.slice(6), { type: type.toLowerCase() });
    } catch (e) {
        return null;
    }
}

/** For each picture the HTML names, the one of the RTF: by order when they are as many, else the next as large. */
function matched(images, pictures) {
    if (images.length === pictures.length) return pictures;
    const near = (attribute, size) => Math.abs(parseInt(attribute, 10) - size) <= 2;
    let next = 0;
    return images.map((image) => {
        const found = pictures.findIndex(({ width, height }, i) => i >= next
            && near(image.getAttribute('width'), width) && near(image.getAttribute('height'), height));
        if (found < 0) return null;
        next = found + 1;
        return pictures[found];
    });
}

/**
 * What was copied: {words}, whether there is text or a table; {files}, the pictures that came with it by their numbers
 * in the text; {missing}, how many did not; {page}, the HTML with marks in their places.
 */
export function copied(html, rtf, takesPictures) {
    const page = parse(html);
    const { body } = page;
    const images = [...body.querySelectorAll('img:not([data-editor-image-id])')].filter((image) => !isMark(image));
    const named = images.filter(isFile);
    const found = takesPictures && rtf && named.length ? matched(named, rtfPictures(rtf)) : [];
    const files = new Map();
    let missing = 0;
    images.filter(isPicture).forEach((image) => {
        const file = takesPictures && (isFile(image) ? found[named.indexOf(image)]?.file() : written(image.src));
        if (file) {
            files.set(files.size, file);
            image.replaceWith(MARK + (files.size - 1) + MARK);
        } else {
            missing++;
        }
    });
    const words = body.cloneNode(true);
    words.querySelectorAll('style, script').forEach((element) => element.remove());
    return {
        words: Boolean(words.querySelector('table') || words.textContent.replace(PLACES, '').trim()),
        files, missing, page: files.size ? page : null,
    };
}

/** The mark Word wrote before a line of a list, and which list the line is in; null for any other line. */
function listed(line) {
    const [, list, level] = (line.getAttribute('style') || '').match(/mso-list:\s*(l\d+)\s+level(\d+)/i) || [];
    const written = list && [...line.querySelectorAll('[style]')].find((part) => /mso-list:\s*ignore/i.test(part.getAttribute('style')));
    if (!written) return null;
    const mark = written.textContent.replace(/\s+/g, '');
    const numbered = NUMBERED.test(mark) || CIRCLED.test(mark);
    // "1.1" and "제1조" say more than a list of ours can: they stay as they are written.
    if (!numbered && !SHAPE.test(mark) && !written.querySelector('img')) return null;
    return { written, tag: numbered ? 'ol' : 'ul', list, level: Math.min(Number(level), DEEPEST), number: parseInt(mark.replace(/^\D/, ''), 10) };
}

/** Makes lists of the lines that stood in lists. */
function makeLists(page, allowed) {
    const inList = new Map();
    page.querySelectorAll('p[style*="mso-list" i]').forEach((line) => {
        const found = listed(line);
        if (found && allowed[found.tag]) inList.set(line, found);
    });
    // The lists the line before stood in, from the outermost.
    let around = [];
    let last = null;
    inList.forEach(({ written, tag, list, level, number }, line) => {
        const goesOn = last && line.previousElementSibling === last;
        if (!goesOn) around = [];
        while (around.length && (around.at(-1).level > level
            || (around.at(-1).level === level && (around.at(-1).tag !== tag || around.at(-1).list !== list)))) around.pop();
        written.remove();
        if (around.at(-1)?.level !== level) {
            const element = page.createElement(tag);
            if (tag === 'ol' && number > 1) element.setAttribute('start', number);
            const outer = around.at(-1);
            if (outer) outer.element.lastElementChild.append(element);
            else line.before(element);
            around.push({ element, tag, list, level });
        }
        const item = page.createElement('li');
        around.at(-1).element.append(item);
        item.append(line);
        // Where the next line is looked for: after the outermost list.
        last = around[0].element;
    });
}

/**
 * The HTML as the editor reads it, {@code page} being what {@link copied} made of it. {@code allowed}: what the board
 * takes, {h1, ol, ul}. What was copied in an editor like this one is as it should be.
 */
export function readable(html, page, allowed) {
    if (html.includes('data-pm-slice')) return html;
    page ??= parse(html);
    tagCells(page);
    makeLists(page, allowed);
    if (allowed.h1) {
        page.querySelectorAll('h1').forEach((title) => {
            const heading = page.createElement('h2');
            heading.append(...title.childNodes);
            title.replaceWith(heading);
        });
    }
    // A picture that stands on a sheet comes in a table of its own in the cell (Excel).
    page.querySelectorAll('td table, th table').forEach((inner) => {
        if (inner.rows.length === 1 && inner.rows[0].cells.length === 1) inner.replaceWith(...inner.rows[0].cells[0].childNodes);
    });
    // One past the most, so that it is still told that some were left out.
    page.querySelectorAll('[colspan]').forEach((cell) => {
        if (cell.colSpan > TABLE_MAX_COLUMNS) cell.colSpan = TABLE_MAX_COLUMNS + 1;
    });
    // The page's rules would only report them, one by one.
    page.querySelectorAll('style').forEach((element) => element.remove());
    page.querySelectorAll('[style]').forEach((element) => element.removeAttribute('style'));
    return page.documentElement.outerHTML;
}
