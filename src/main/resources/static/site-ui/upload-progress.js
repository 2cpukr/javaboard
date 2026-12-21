"use strict";

// Sending files shows how far it is (user request 2026-12-21): a toast with a bar at the "파일 추가" button,
// "파일 올리는 중 45% · 5.4MB / 12.0MB", until the server has answered (site-ui/toast.js javaboardProgressToast).
// - window.javaboardUpload(url, body, near, headers) sends a FormData and resolves with { status, url, text }
//   (url: where the answer came from, after redirects); the web editor sends its images with it.
// - A post form (data-keep-post) with newly chosen files is sent this way instead of by the browser, its send button
//   locked as "올리는 중…": a redirect (the post, or the sign-in or check page when the pass ran out) is followed; after
//   any other answer (the form again with its errors, where nothing was saved) the browser sends the form itself and
//   shows that answer. Without files, or without this script, the form is sent as before.
(() => {
    const UNITS = ["KB", "MB", "GB", "TB"];

    /** The same text as the server's ByteSizes, with one decimal for megabytes and up: "512B", "340KB", "5.4MB". */
    function byteSize(bytes) {
        if (bytes < 1024) {
            return bytes + "B";
        }
        let value = bytes;
        let unit = -1;
        while (value >= 1024 && unit < UNITS.length - 1) {
            value /= 1024;
            unit++;
        }
        return (unit === 0 ? String(Math.round(value)) : value.toFixed(1)) + UNITS[unit];
    }

    function upload(url, body, near, headers) {
        const toast = window.javaboardProgressToast ? window.javaboardProgressToast(near) : null;
        return new Promise((resolve, reject) => {
            const request = new XMLHttpRequest();
            request.open("POST", url);
            Object.entries(headers || {}).forEach(([name, value]) => request.setRequestHeader(name, value));
            request.upload.addEventListener("progress", event => {
                if (!toast) {
                    return;
                }
                if (!event.lengthComputable) {
                    toast.show(null, "파일 올리는 중…");
                } else if (event.loaded >= event.total) {
                    toast.show(1, "파일을 다 올렸습니다. 저장하는 중…");
                } else {
                    const percent = Math.floor(event.loaded / event.total * 100);
                    toast.show(event.loaded / event.total,
                        `파일 올리는 중 ${percent}% · ${byteSize(event.loaded)} / ${byteSize(event.total)}`);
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
            toast?.show(0, "파일 올리는 중 0%");
            request.send(body);
        });
    }

    window.javaboardUpload = upload;

    const form = document.querySelector("form[data-keep-post]");
    if (!form) {
        return;
    }
    let sending = false;
    // On the document, so the web editor has filled the form first and a submit it held back is left alone.
    document.addEventListener("submit", async event => {
        const files = form.querySelector("input[type=file][name=files]");
        if (event.target !== form || event.defaultPrevented || !files || files.files.length === 0) {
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
        const near = form.querySelector(".attachment-add:not([hidden])") || files;
        try {
            const answer = await upload(form.action, new FormData(form), near);
            if (answer.url && new URL(answer.url).pathname !== new URL(form.action).pathname) {
                location.assign(answer.url);
                return;
            }
            // Not accepted (the form again with its errors, or an error page): nothing was saved, so the browser
            // sends the form itself and shows the answer.
            form.submit();
        } catch (error) {
            sending = false;
            if (button) {
                button.disabled = false;
                button.textContent = label;
            }
            window.javaboardToast?.("파일을 올리지 못했습니다. 연결을 확인하고 다시 시도하세요.", near);
        }
    });
})();
