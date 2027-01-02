"use strict";

// Calls to the admin JSON API, shared by every admin page script.
// adminApi.client("../api/admin/members") returns request(path, options): it sends the session cookie and the CSRF
// header, sets JSON headers (options.json is sent as the JSON body), returns the parsed JSON answer (or null; with
// options.html the answer's HTML as text) and
// throws an Error with status, message (the problem detail) and fields (validation errors) when the answer is not OK.
// adminApi.showErrors(box, error, labels, scope) shows such an error: at the boxes it is about, else in a form's error box.
// adminApi.saveForm(form, { errors, labels, send, done }) saves a settings form, or the form of a dialog opened with
// adminDialogs.open: on submit its button is off and the
// error box empty while send() runs, then the page reloads with the notice done (text, or done(result) for send's
// answer); on an error the box shows it and the button works again. A settings form (one with an id, outside a dialog) is
// not saved when what it shows was saved elsewhere meanwhile (another tab, another administrator): it sends every value, so
// the ones not touched here would silently go back to what they were when the page was opened. A form that a script of its
// own saves calls requireDrawn(form) for this, and drawnAnew(form) once it was saved without the page being loaded again;
// requireSame(was, now) is the same for what a script read by itself. adminDialogs.editor and loaded do it by themselves
// (AdminSaveRulesTest: every script that saves over what is stored does one of these).
// adminApi.imageUpload({...}) uploads the image picked in a file input at once (upload(formData) resolves to
// { imageFile, url }), keeps the name the server gives in a hidden field and shows it; the returned show(url) sets or
// clears the preview (when a form is filled). One larger than the input's data-max-bytes (none: any size) is sent smaller
// (site-ui/photo-turn.js, which the page loads); status, beside the input, tells so, or why it was not taken.
// adminApi.uploaded(form) waits for such a picture before the form is saved. moveButtons, switches and pageNow are
// described below.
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

    // What is wrong with a box is shown at that box of the scope (the dialog or form the error box is in, or the given one),
    // and then nothing here (field-errors.js, user decision 2027-01-02). The rest is told in the error box: the message, or that
    // the server could not be reached, then one line per field that has no box, named with labels ({ field: "label" }).
    function showErrors(box, error, labels = {}, scope = box.closest("dialog") ?? box.closest("form")) {
        box.replaceChildren();
        const fields = error.fields && typeof error.fields === "object" ? error.fields : {};
        const names = Object.keys(fields);
        const left = scope && names.length ? window.adminFieldErrors.show(scope, fields) : names;
        if (names.length && !left.length) {
            box.hidden = true;
            return;
        }
        const atBoxes = names.filter(name => !left.includes(name)).flatMap(name => fields[name]);
        if (!atBoxes.includes(error.message)) {
            const message = document.createElement("p");
            const [said, ...more] = (error.status ? error.message : connectionError).split("\n"); // What follows is a detail, shown small.
            message.textContent = said;
            box.append(message);
            if (more.length) {
                const detail = document.createElement("p");
                detail.className = "mt-1 break-all text-xs text-slate-500";
                detail.textContent = more.join(" ");
                box.append(detail);
            }
        }
        if (error.signedOut) {
            appendSignInAgain(box);
        }
        const list = document.createElement("ul");
        list.className = "mt-1 list-disc space-y-0.5 pl-5";
        for (const field of left) {
            const name = field.replace(/\[\d+]$/, "");
            for (const text of [fields[field]].flat()) {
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
        box.hidden = false;
        if (box.closest("dialog") && !atBoxes.length) {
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

    /** The pictures on their way by form (one may have several inputs): resolves to whether all were taken. */
    const uploads = new WeakMap();

    /** Resolves once no picture picked in the form is on its way; throws when the one waited for was not taken. */
    async function uploaded(form) {
        if (await uploads.get(form) === false) {
            throw Object.assign(new Error("그림을 올리지 못해 저장하지 않았습니다."), { status: 400 });
        }
    }

    function imageUpload({ input, nameField, preview, status, upload, errors, labels = {} }) {
        const LOOKS = { hint: "text-xs text-slate-500", done: "text-sm text-slate-700", refused: "text-sm font-medium text-rose-700" };
        const hint = status.textContent;
        const most = Number(input.dataset.maxBytes);
        const megabytes = bytes => `${Math.ceil(bytes / 1024 / 1024 * 10) / 10}MB`;
        let signedOut = false;
        let wanted = 0; // Which upload: picking another picture, or filling the form for something else, leaves the one before.

        function tell(text, look) {
            status.textContent = text;
            status.className = `mt-1 block ${LOOKS[look]}`;
        }

        function show(url) {
            wanted++;
            preview.hidden = !url;
            if (url) {
                preview.src = url;
            } else {
                preview.removeAttribute("src");
            }
            tell(hint, "hint");
        }

        // The file as it can be sent: itself, or a smaller copy.
        async function fitting(file) {
            if (!(file.size > most)) {
                return file;
            }
            if (!input.accept.split(",").includes(file.type)) {
                throw new Error("PNG, JPEG, GIF, WebP 그림만 올릴 수 있습니다.");
            }
            const smaller = await window.javaboardShrinkPhoto(file, most);
            if (!smaller) {
                throw new Error(`${file.type === "image/gif" ? "움직이는 그림은" : "이 그림은"} 줄여서 올릴 수 없습니다. `
                    + `${megabytes(most)} 이하로 만들어 다시 골라 주세요(지금 ${megabytes(file.size)}).`);
            }
            return smaller;
        }

        // Resolves to whether the picture was taken, or is not wanted any more.
        async function send(file) {
            const turn = ++wanted;
            tell("올리는 중…", "done");
            try {
                const sent = await fitting(file);
                const body = new FormData();
                body.append("file", sent);
                const stored = await upload(body);
                if (turn !== wanted) {
                    return true;
                }
                nameField.value = stored.imageFile;
                show(stored.url);
                if (sent !== file) {
                    tell(`${megabytes(file.size)}라서 ${megabytes(most)} 아래로 줄여 올렸습니다.`, "done");
                }
                errors.hidden ||= signedOut;
                signedOut = false;
                return true;
            } catch (error) {
                if (turn !== wanted) {
                    return true;
                }
                input.value = "";
                input.dispatchEvent(new Event("input", { bubbles: true })); // As if it had been emptied by hand.
                tell(error instanceof TypeError ? connectionError : error.message, "refused");
                if (error.signedOut) {
                    signedOut = true;
                    showErrors(errors, error, labels); // It has the link to sign in again.
                }
                return false;
            }
        }

        // The browser tells nothing when the file it holds is picked again, though it may have been drawn anew since: the
        // input lets go of it while the browser asks, and has it back when nothing was picked.
        let held = null;
        input.addEventListener("click", () => {
            held = new DataTransfer();
            [...input.files].forEach(file => held.items.add(file));
            input.value = "";
        });
        input.addEventListener("cancel", () => {
            if (held && !input.value) {
                input.files = held.files;
            }
        });

        input.addEventListener("change", () => {
            const file = input.files[0];
            if (file) {
                const { form } = input;
                const work = Promise.all([uploads.get(form), send(file)]).then(taken => !taken.includes(false))
                    .finally(() => uploads.get(form) === work && uploads.delete(form));
                uploads.set(form, work);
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
                await requireDrawn(form);
                const result = await send();
                window.adminDialogs.finish(form.closest("dialog"), typeof done === "function" ? done(result) : done);
            } catch (error) {
                button.disabled = false;
                showErrors(errors, error, labels, form);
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
                    window.adminNotice.reloadWith();
                } catch (error) {
                    button.disabled = false;
                    window.adminNotice.show(error.message);
                }
            });
        }
    }

    // On/off switches (admin-switch) of a table's rows, saved as soon as they are pressed: save(box) runs, then the page is
    // loaded again, as other rows may change with it, and tells what(box) ("배너 '...'을(를)") was switched on or off, at that
    // row (its data-id). When it could not be saved the switch goes back, as it does when asks(box), run first, resolves to false.
    function switches(boxes, { save, what, asks = null }) {
        for (const box of document.querySelectorAll(boxes)) {
            box.addEventListener("change", async () => {
                if (asks && !await asks(box)) {
                    box.checked = !box.checked;
                    return;
                }
                box.disabled = true;
                try {
                    await save(box);
                    window.adminNotice.reloadWith(`${what(box)} ${box.checked ? "켰습니다" : "껐습니다"}.`, box.closest("tr").dataset.id);
                } catch (error) {
                    box.checked = !box.checked;
                    box.disabled = false;
                    box.focus();
                    window.adminNotice.failed(error);
                }
            });
        }
    }

    // This page as the server has it now, for what may have changed on it since it was opened; null when it did not answer
    // or answered with another one (the sign-in page).
    async function pageNow() {
        const html = await fetch(window.location.href, { cache: "no-store", headers: { Accept: "text/html" } })
            .then(response => response.ok && !response.redirected ? response.text() : null).catch(() => null);
        return html && new DOMParser().parseFromString(html, "text/html");
    }

    /**
     * What the server drew in a form, whatever was typed since: its fields as they started, its pressed buttons and its
     * data-*. Left out is what differs each time it is drawn (the CSRF token, data-now) and what is never shown (passwords).
     */
    function drawnIn(form) {
        const value = field => ["checkbox", "radio"].includes(field.type) ? [field.value, field.defaultChecked]
            : field.options ? [...field.options].filter(option => option.defaultSelected).map(option => option.value)
            : field.defaultValue ?? field.getAttribute("aria-pressed");
        return [{ ...form.dataset, now: null }, [...form.elements]
            .filter(field => field.name !== "_csrf" && !["password", "file"].includes(field.type))
            .map(field => [field.name || field.id, value(field)])];
    }

    /** The page's own forms as they were drawn, before a script sets one of their hidden boxes; dialogs are filled by scripts. */
    const drawn = new Map([...document.forms].filter(form => form.getAttribute("id") && !form.closest("dialog"))
        .map(form => [form, drawnIn(form)]));

    async function drawnNow(form) {
        const now = (await pageNow())?.getElementById(form.getAttribute("id"));
        return now && drawnIn(now);
    }

    /**
     * Refuses (409) when was, which a form was filled from, is not what the server has now: saving would put the older values
     * back. again says how to see the ones of now; the page behind a dialog is loaded again once the dialog is left.
     */
    function requireSame(was, now, { dialog = null, again = dialog ? "이 창을 닫고 다시 열면" : "화면을 새로 고치면" } = {}) {
        if (JSON.stringify(was) !== JSON.stringify(now)) {
            window.adminDialogs.outdated(dialog);
            throw Object.assign(new Error(`그사이 다른 창에서 값이 바뀌어 저장하지 않았습니다. ${again} 지금 값이 보입니다.`), { status: 409 });
        }
    }

    /** Refuses when the server draws the form with other values now. When it does not answer, saving says so itself. */
    async function requireDrawn(form, options) {
        const now = drawn.has(form) && await drawnNow(form);
        if (now) {
            requireSame(drawn.get(form), now, options);
        }
    }

    /** The form was saved and stays: from now on it goes by what is stored now. */
    async function drawnAnew(form) {
        const now = await drawnNow(form);
        if (now) {
            drawn.set(form, now);
        }
    }

    window.adminApi = { client, csrfToken, showErrors, connectionError, imageUpload, uploaded, saveForm, moveButtons, switches,
        pageNow, requireSame, requireDrawn, drawnAnew };
})();
