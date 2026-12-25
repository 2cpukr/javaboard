// Sends the editor's pictures to the site (EditorImageController): one too large is made smaller first, all that are on
// their way show in one toast, and one that is not taken comes back with the words why.
const TYPES = ['image/png', 'image/jpeg', 'image/gif', 'image/webp'];
export const IMAGE_TYPES = TYPES.join(',');
/** How wide one that is made smaller stays: the figures of a large screen's picture can still be read in the original. */
const LARGE_WIDTH = 3000;

/** @param near what the toast shows at; {@code signedOut} is said when the login has ended */
export function pictureSender(box, near, signedOut) {
    const { uploadUrl, imageMaxSize } = box.dataset;
    const maxBytes = Number(box.dataset.imageMaxBytes || 0);
    const csrf = box.closest('form').querySelector('input[name=_csrf]');
    // The administrators' pages have no toasts.
    const toast = window.javaboardProgressToast?.(near);
    let parts = [];

    function showParts() {
        const done = parts.filter((part) => part.done).length;
        if (done === parts.length) {
            parts = [];
            toast?.close();
            return;
        }
        const sum = (sizeOf) => parts.reduce((total, part) => total + sizeOf(part), 0);
        toast?.show(sum(({ size, sent }) => size * sent) / sum(({ size }) => size),
            parts.length > 1 ? `사진 ${done}/${parts.length}장 올리는 중` : '사진 올리는 중');
    }

    /** The picture's part in the toast, moved by site-ui/upload-progress.js like a toast of its own. */
    function partOf(file) {
        const part = { size: file.size || 1, sent: 0, done: false };
        parts.push(part);
        return {
            show(sent) {
                part.sent = sent ?? part.sent;
                showParts();
            },
            close() {
                part.sent = 1;
                part.done = true;
                showParts();
            },
        };
    }

    async function taken(file, progress) {
        if (!TYPES.includes(file.type)) return { refused: '이미지 파일(PNG, JPEG, GIF, WebP)만 넣을 수 있습니다.' };
        const picture = maxBytes && file.size > maxBytes ? await window.javaboardShrinkPhoto?.(file, maxBytes, LARGE_WIDTH) : file;
        if (!picture) return { refused: '이미지는 ' + imageMaxSize + '까지 넣을 수 있습니다.' };
        const body = new FormData();
        body.append('file', picture);
        body.append('_csrf', csrf.value);
        let answer;
        try {
            answer = await window.javaboardUpload(uploadUrl, body, toast && progress, { Accept: 'application/json' });
        } catch (e) {
            return { refused: '이미지를 올리지 못했습니다. 잠시 후 다시 시도하세요.' };
        }
        const { status } = answer;
        let result = {};
        try {
            result = JSON.parse(answer.text);
        } catch (e) {
            // A 413 from the web server in front (nginx) has no JSON detail, nor has an ended login.
        }
        if (status >= 200 && status < 300 && result.id) return { ...result, file: picture };
        if (status === 401 || (status === 403 && !result.detail)) return { refused: signedOut, all: true };
        return { refused: result.detail || (status === 413 ? '파일이 너무 큽니다.' : '이미지를 올리지 못했습니다.'),
            all: status === 403 || status === 429 };
    }

    /**
     * Sends pictures that belong together; gives {@code send(file)} for each of them: {id, width, height, file} with the
     * file as it was sent, or {refused, all} with the reason, {@code all} when it holds for every other picture as well
     * (signed out, over a limit): the ones after it are then not sent.
     */
    return (files) => {
        const progress = new Map(files.map((file) => [file, partOf(file)]));
        let refusedAll = null;
        showParts();
        return async (file) => {
            try {
                const answer = refusedAll || await taken(file, progress.get(file));
                if (answer.all) refusedAll = answer;
                return answer;
            } finally {
                progress.get(file).close();
            }
        };
    };
}

/** What to say of the pictures that were not taken ({name, refused, all}), each reason once. */
export function refusals(notTaken) {
    const reasons = new Map();
    notTaken.forEach(({ name, refused, all }) => reasons.set(refused, [...(reasons.get(refused) || []), ...(all ? [] : [name])]));
    return [...reasons].map(([reason, names]) => (names.length > 3 ? `사진 ${names.length}장: ` : names.length ? names.join(', ') + ': ' : '') + reason)
        .join('\n');
}
