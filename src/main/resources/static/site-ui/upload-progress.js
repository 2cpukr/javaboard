"use strict";

// Sending files shows how far it is (user request 2026-12-21): a toast with a bar at the files' button,
// "파일 올리는 중 45% (5.4MB / 12.0MB)", until the server has answered (site-ui/toast.js javaboardProgressToast).
// - window.javaboardUpload(url, body, near, headers, what) sends a FormData and resolves with { status, url, text }
//   (url: where the answer came from, after redirects; what: "파일" unless the toast should name it otherwise). A
//   comment sends its photo with it (site-ui/comment-media.js) and the web editor its images, several at once: in place
//   of the element near it gives { show(fraction, message), close() } of its own, for one toast for them all.
// - A post form (data-keep-post), or another one marked data-upload="사진" (what its files are called), with newly chosen files is sent this way instead of by the browser, its send button
//   locked as "올리는 중…": a redirect (the post, or the sign-in or check page when the pass ran out) is followed. The
//   form sent back with its errors (nothing was saved) has them shown on this page (site-ui/form-errors.js), so the
//   files stay chosen; after any other answer (an error page) the browser sends the form itself and shows that. Without
//   files, or without this script, the form is sent as before. "javaboard:unsent" on the form says that it is still here,
//   "javaboard:sent" that the page is about to go (unsent-text.js).
(() => {
    /** Steady while the count grows: "340KB", "5.4MB" (site-ui/byte-size.js). */
    const byteSize = (bytes) => window.javaboardByteSize(bytes, true);

    function upload(url, body, near, headers, what = "파일") {
        const toast = near?.show ? near : window.javaboardProgressToast?.(near);
        return new Promise((resolve, reject) => {
            const request = new XMLHttpRequest();
            request.open("POST", url);
            Object.entries(headers || {}).forEach(([name, value]) => request.setRequestHeader(name, value));
            request.upload.addEventListener("progress", event => {
                if (!toast) {
                    return;
                }
                if (!event.lengthComputable) {
                    toast.show(null, `${what} 올리는 중…`);
                } else if (event.loaded >= event.total) {
                    toast.show(1, `${what}을 다 올렸습니다. 저장하는 중…`);
                } else {
                    const percent = Math.floor(event.loaded / event.total * 100);
                    toast.show(event.loaded / event.total,
                        `${what} 올리는 중 ${percent}% (${byteSize(event.loaded)} / ${byteSize(event.total)})`);
                }
            });
            request.addEventListener("load", () => {
                toast?.close();
                resolve({ status: request.status, url: request.responseURL, text: request.responseText });
            });
            const failed = () => {
                toast?.close();
                reject(new Error("upload failed"));
            };
            request.addEventListener("error", failed);
            request.addEventListener("abort", failed);
            toast?.show(0, `${what} 올리는 중 0%`);
            request.send(body);
        });
    }

    window.javaboardUpload = upload;

    const form = document.querySelector("form[data-keep-post], form[data-upload]");
    if (!form) {
        return;
    }
    const what = form.dataset.upload || "파일";
    const leave = () => form.dispatchEvent(new CustomEvent("javaboard:sent", { bubbles: true }));
    let sending = false;
    // On the document, so the web editor has filled the form first and a submit it held back is left alone.
    document.addEventListener("submit", async event => {
        // More than one box of files where each is for something else: filesA and filesB (games/vote.html).
        const chosen = [...form.querySelectorAll("input[type=file][name^=files]")].filter(input => input.files.length > 0);
        if (event.target !== form || event.defaultPrevented || chosen.length === 0) {
            return;
        }
        event.preventDefault();
        if (sending) {
            return;
        }
        sending = true;
        const button = event.submitter || form.querySelector("button[type=submit]");
        const label = button ? button.textContent : "";
        if (button) {
            button.disabled = true;
            button.textContent = "올리는 중…";
        }
        const unlock = () => {
            sending = false;
            if (button) {
                button.disabled = false;
                button.textContent = label;
            }
            form.dispatchEvent(new CustomEvent("javaboard:unsent"));
        };
        const near = form.querySelector(":is(.attachment-add, .message-photo-add):not([hidden])") || chosen[0];
        // A large photo may still be on its way to being smaller (site-ui/attachments.js).
        if ((await Promise.all(chosen.map(input => input.javaboardReady?.()))).includes(false)) {
            unlock();
            return;
        }
        try {
            const answer = await upload(form.action, new FormData(form), near, {}, what);
            if (answer.url && new URL(answer.url).pathname !== new URL(form.action).pathname) {
                leave();
                location.assign(answer.url);
                return;
            }
            if (window.javaboardFormErrors?.take(form, answer.text)) {
                unlock();
                return;
            }
            // An error page: nothing was saved, so the browser sends the form itself and shows the answer.
            leave();
            form.submit();
        } catch (error) {
            unlock();
            window.javaboardToast?.(`${what}을 올리지 못했습니다. 연결을 확인하고 다시 시도하세요.`, near);
        }
    });
})();
