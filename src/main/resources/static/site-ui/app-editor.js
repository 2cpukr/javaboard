// The web editor inside the member app (templates/app/editor.html, opened in the app's web view). The page knows no
// member and gets no token: the app hands over the allowed tools and the document, uploads and fetches the pictures
// itself with its own token, and takes the finished document back.
//
// The app calls window.javaboardApp (open, insertImage, insertVideo, showImage, replaceImage, send); the page answers through the
// JavaboardApp channel with JSON: ready, opened {doc}, pickImages, needImage {id},
// turnImage {id, quarters} (clockwise, answered with replaceImage), readVideo {address} (TikTok's short address, answered
// with insertVideo), length {length, links} (of the text, as it is written, and the
// addresses that stand alone on a line), value {doc, text, html}.
(() => {
    const box = document.querySelector('[data-app-editor]');
    const tell = (type, more = {}) => {
        if (window.JavaboardApp) window.JavaboardApp.postMessage(JSON.stringify({ type, ...more }));
    };
    /** The pictures the app has handed over, by number, as data: addresses. */
    const pictures = new Map();
    const asked = new Set();
    let uploadUrl = '';
    let exporting = false;
    let started = null;
    const text = box.closest('form').querySelector('textarea[name=content]');
    let length = -1;
    // The editor keeps the text as the server counts it in this box while the member writes.
    text.addEventListener('input', () => {
        if (text.value.length === length) return;
        length = text.value.length;
        // The addresses alone on a line are the ones that get a summary: the app says when it comes.
        const links = text.value.split('\n').map((line) => line.trim()).filter((line) => /^https?:\/\/\S+$/i.test(line));
        tell('length', { length, links });
    });

    function imageAddress(id) {
        if (exporting) return uploadUrl + '/' + encodeURIComponent(id);
        const key = String(id);
        if (!pictures.has(key) && !asked.has(key)) {
            asked.add(key);
            tell('needImage', { id: Number(id) });
        }
        // An empty picture until the app hands it over.
        return pictures.get(key) || 'data:image/gif;base64,R0lGODlhAQABAIAAAAAAAP///yH5BAEAAAAALAAAAAABAAEAAAIBRAA7';
    }

    window.javaboardApp = {
        /** Starts the editor once: {features, colors, uploadUrl, doc} as GET /api/v1/boards/{code}/editor gives them,
         *  turnsImages: true from an app that can turn pictures and readsVideos: true from one that can ask the server
         *  which video a short address is (GET /api/v1/editor/video). */
        open(form) {
            if (started) return;
            uploadUrl = form.uploadUrl || '';
            box.dataset.features = (form.features || []).join(',');
            box.dataset.colors = (form.colors || []).join(',');
            box.querySelector('input[name=contentDoc]').value = form.doc || '';
            started = window.javaboardRichEditor.start(box, {
                imageAddress,
                pickImages: () => tell('pickImages'),
                turnImage: form.turnsImages ? (id, quarters) => tell('turnImage', { id: Number(id), quarters }) : null,
                readVideo: form.readsVideos ? (address) => tell('readVideo', { address }) : null,
            });
            tell('opened', { doc: JSON.stringify(started.documentNow()) });
        },
        /** Puts an uploaded picture at the cursor. */
        insertImage(id, fileName, address) {
            pictures.set(String(id), address);
            started.insertImage(id, fileName);
        },
        /** Puts in the TikTok video the page asked for (readVideo). */
        insertVideo(id) {
            started.insertVideo(String(id));
        },
        /** Puts an uploaded turned picture in the place of the one it was turned from. */
        replaceImage(id, newId, address) {
            pictures.set(String(newId), address);
            started.replaceImage(id, newId);
        },
        /** Shows a picture of the document the page asked for (needImage). */
        showImage(id, address) {
            if (!address.startsWith('data:image/')) return;
            pictures.set(String(id), address);
            box.querySelectorAll('img[data-editor-image-id]').forEach((image) => {
                if (image.dataset.editorImageId === String(id)) image.src = address;
            });
        },
        /** Answers with the document, its text (as the server counts it) and HTML for the app's preview. */
        send() {
            started.syncText();
            exporting = true;
            const html = started.htmlNow();
            exporting = false;
            tell('value', { doc: JSON.stringify(started.documentNow()), text: text.value, html });
        },
    };
    tell('ready');
})();
