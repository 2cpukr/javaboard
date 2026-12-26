"use strict";

// Calls to the admin JSON API, shared by every admin page script.
// adminApi.client("../api/admin/members") returns request(path, options): it sends the session cookie and the CSRF
// header, sets JSON headers (options.json is sent as the JSON body), returns the parsed JSON answer (or null; with
// options.html the answer's HTML as text) and
// throws an Error with status, message (the problem detail) and fields (validation errors) when the answer is not OK.
// adminApi.showErrors(box, error, labels) shows such an error in a form's error box.
// adminApi.saveForm(form, { errors, labels, send, done }) saves a settings form: on submit its button is off and the
// error box empty while send() runs, then the page reloads with the notice done (text, or done(result) for send's
// answer); on an error the box shows it and the button works again.
// adminApi.imageUpload({...}) uploads the image picked in a file input at once (upload(formData) resolves to
// { imageFile, url }), keeps the name the server gives in a hidden field and shows it; the returned show(url) sets or
// clears the preview (when a form is filled).
(() => {
    const connectionError = "서버에 연결하지 못했습니다. 로그인 상태를 확인해 주세요.";

    function csrfToken() {
        const cookie = document.cookie.split(";").map(value => value.trim())
            .find(value => value.startsWith("XSRF-TOKEN="));
        return cookie ? decodeURIComponent(cookie.slice("XSRF-TOKEN=".length)) : "";
    }

    function client(basePath) {
        const base = new URL(basePath, window.location.href);
        return async function request(path = "", options = {}) {
            const { json, html, headers, ...rest } = options;
            const response = await fetch(path ? new URL(path, base.href + "/") : base, {
                ...rest,
                ...(json !== undefined ? { body: JSON.stringify(json) } : {}),
                credentials: "same-origin",
                cache: "no-store",
                redirect: "error",
                headers: {
                    Accept: `${html ? "text/html" : "application/json"}, application/problem+json`,
                    ...(json !== undefined ? { "Content-Type": "application/json" } : {}),
                    "X-XSRF-TOKEN": csrfToken(),
                    ...headers
                }
            });
            if (response.ok && html) {
                return response.text();
            }
            const body = response.headers.get("Content-Type")?.includes("json")
                ? await response.json().catch(() => null) : null;
            if (!response.ok) {
                const error = new Error(typeof body?.detail === "string" ? body.detail : "요청을 처리하지 못했습니다.");
                error.status = response.status;
                error.fields = body?.errors;
                error.signedOut = body?.signedOut === true;
                throw error;
            }
            return body;
        };
    }

    // The error's message (or the fallback when the server could not be reached), then one line per invalid field,
    // named with labels ({ field: "label" }); "groupCodes[0]" is shown as "groupCodes".
    function showErrors(box, error, labels = {}, fallback = connectionError) {
        box.replaceChildren();
        const message = document.createElement("p");
        message.textContent = error.status ? error.message : fallback;
        box.append(message);
        if (error.signedOut) {
            appendSignInAgain(box);
        }
        if (error.fields && typeof error.fields === "object") {
            const list = document.createElement("ul");
            list.className = "mt-1 list-disc space-y-0.5 pl-5";
            for (const [field, messages] of Object.entries(error.fields)) {
                const name = field.replace(/\[\d+]$/, "");
                for (const text of Array.isArray(messages) ? messages : [messages]) {
                    if (text === error.message) {
                        continue; // Said above already: the refusal is about this one field.
                    }
                    const item = document.createElement("li");
                    item.textContent = `${Object.hasOwn(labels, name) ? labels[name] : field}: ${text}`;
                    list.append(item);
                }
            }
            if (list.childElementCount) {
                box.append(list);
            }
        }
        box.hidden = false;
        if (box.closest("dialog")) {
            box.scrollIntoView({ block: "nearest" }); // The buttons stay in sight, so the form may be scrolled far below.
        }
    }

    // The sign-in ran out (ExpiredAdminSessionHandler): sign in again in a new tab, so what was typed stays here and
    // the same dialog saves again. The address is this screen's own sign-in page, next to its logout form.
    function appendSignInAgain(box) {
        const logout = document.querySelector("form.logout");
        if (!logout) {
            return;
        }
        const help = document.createElement("p");
        help.className = "mt-1";
        help.textContent = "아래 링크를 누르면 새 탭에 관리자 로그인 화면이 열립니다. "
            + "거기서 다시 로그인한 뒤 이 창으로 돌아와 저장을 다시 누르면, 쓴 내용 그대로 저장됩니다.";
        const link = document.createElement("a");
        link.href = logout.action.replace(/logout$/, "login");
        link.target = "_blank";
        link.rel = "noopener";
        link.className = "font-semibold underline";
        link.textContent = "새 탭에서 다시 로그인하기";
        const line = document.createElement("p");
        line.className = "mt-1";
        line.append(link);
        box.append(help, line);
    }

    function imageUpload({ input, nameField, preview, status, upload, errors, labels = {} }) {
        const hint = status.textContent;

        function show(url) {
            preview.hidden = !url;
            if (url) {
                preview.src = url;
            } else {
                preview.removeAttribute("src");
            }
            status.textContent = hint;
        }

        input.addEventListener("change", async () => {
            const file = input.files[0];
            if (!file) {
                return;
            }
            const body = new FormData();
            body.append("file", file);
            status.textContent = "올리는 중…";
            try {
                const uploaded = await upload(body);
                nameField.value = uploaded.imageFile;
                show(uploaded.url);
                errors.hidden = true;
            } catch (error) {
                input.value = "";
                status.textContent = hint;
                showErrors(errors, error, labels);
            }
        });
        return show;
    }

    function saveForm(form, { button = form.querySelector("button[type=submit]"), errors, labels = {}, send, done }) {
        form.addEventListener("submit", async event => {
            event.preventDefault();
            button.disabled = true;
            errors.replaceChildren();
            errors.hidden = true;
            try {
                const result = await send();
                window.adminNotice.reloadWith(typeof done === "function" ? done(result) : done);
            } catch (error) {
                showErrors(errors, error, labels);
                button.disabled = false;
            }
        });
    }

    // ▲▼ buttons (data-direction UP·DOWN) inside rows carrying data-id: PATCH {direction} to path(id) through request,
    // then the screen again in its new order.
    function moveButtons(request, { buttons, row, path }) {
        for (const button of document.querySelectorAll(buttons)) {
            button.addEventListener("click", async () => {
                const id = encodeURIComponent(button.closest(row).dataset.id);
                button.disabled = true;
                try {
                    await request(path(id), { method: "PATCH", json: { direction: button.dataset.direction } });
                    window.location.reload();
                } catch (error) {
                    button.disabled = false;
                    window.adminNotice.show(error.message);
                }
            });
        }
    }

    window.adminApi = { client, csrfToken, showErrors, connectionError, imageUpload, saveForm, moveButtons };
})();
