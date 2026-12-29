// The pictures of a text copied in Word. Its HTML only names files on the writer's computer, which no page may read; the
// same copy as RTF, the other form Word gives, holds the pictures themselves as rows of hexadecimal digits.

const KINDS = { pngblip: 'image/png', jpegblip: 'image/jpeg' };
/** Groups whose pictures are not in the text, or are there once more in an older form. */
const ELSEWHERE = new Set(['nonshppict', 'shprslt', 'listpicture', 'header', 'headerl', 'headerr', 'headerf',
    'footer', 'footerl', 'footerr', 'footerf']);
/** Twentieths of a point (RTF's sizes) in a pixel of the HTML. */
const TWIPS = 15;

const isLetter = (code) => (code >= 97 && code <= 122) || (code >= 65 && code <= 90);
const isDigit = (code) => code >= 48 && code <= 57;

/** The bytes the digits stand for; what is between them (line ends) does not count. */
function bytesOf(parts) {
    const bytes = new Uint8Array(parts.reduce((sum, { length }) => sum + length, 0) >> 1);
    let length = 0;
    let high = -1;
    for (const part of parts) {
        for (let i = 0; i < part.length; i++) {
            const code = part.charCodeAt(i);
            const value = isDigit(code) ? code - 48 : code >= 97 && code <= 102 ? code - 87 : code >= 65 && code <= 70 ? code - 55 : -1;
            if (value < 0) continue;
            if (high < 0) {
                high = value;
            } else {
                bytes[length++] = high * 16 + value;
                high = -1;
            }
        }
    }
    return bytes.subarray(0, length);
}

/**
 * The pictures in the order they stand in the text: {width, height} in pixels as shown and {@code file()}, null for a
 * kind browsers do not show (a drawing).
 */
export function rtfPictures(rtf) {
    if (!rtf.startsWith('{\\rtf')) return [];
    const pictures = [];
    // Per open group: whether it is left out, and the picture whose digits stand right in it.
    const open = [];
    let group = { skipped: false, picture: null };
    for (let at = 0; at < rtf.length;) {
        const char = rtf[at];
        if (char === '{') {
            open.push(group);
            group = { skipped: group.skipped, picture: null };
            at++;
        } else if (char === '}') {
            group = open.pop() || { skipped: false, picture: null };
            at++;
        } else if (char === '\\') {
            let end = at + 1;
            if (!isLetter(rtf.charCodeAt(end))) {
                at = end + (rtf[end] === "'" ? 3 : 1);
                continue;
            }
            while (isLetter(rtf.charCodeAt(end))) end++;
            const word = rtf.slice(at + 1, end);
            const from = end;
            if (rtf[end] === '-') end++;
            while (isDigit(rtf.charCodeAt(end))) end++;
            const number = parseInt(rtf.slice(from, end), 10);
            at = rtf[end] === ' ' ? end + 1 : end;
            const { picture } = group;
            if (word === 'bin') at += Math.max(number || 0, 0);
            else if (ELSEWHERE.has(word)) group.skipped = true;
            else if (word === 'pict' && !group.skipped) pictures.push(group.picture = { type: null, sizes: {}, digits: [] });
            else if (picture && KINDS[word]) picture.type = KINDS[word];
            else if (picture && word.startsWith('pic')) picture.sizes[word] = number;
        } else {
            let end = at + 1;
            while (end < rtf.length && rtf[end] !== '{' && rtf[end] !== '}' && rtf[end] !== '\\') end++;
            if (group.picture) group.picture.digits.push(rtf.slice(at, end));
            at = end;
        }
    }
    return pictures.map(({ type, sizes, digits }) => ({
        width: sizes.picwgoal * (sizes.picscalex ?? 100) / 100 / TWIPS,
        height: sizes.pichgoal * (sizes.picscaley ?? 100) / 100 / TWIPS,
        file: () => {
            const bytes = type && bytesOf(digits);
            return bytes?.length ? new File([bytes], 'image.' + type.slice(6), { type }) : null;
        },
    }));
}
