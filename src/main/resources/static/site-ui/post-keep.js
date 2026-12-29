"use strict";

// Keeps an unsent post (fragments/head.html, every site page). Sending the post form (board/write.html, marked
// data-keep-post) copies its title, text, the board skin's fields (extras[...]), its poll, giveaway and choices into this tab's
// sessionStorage. When the post does not go up because the Turnstile pass or the sign-in ran out, the check or the
// login page sends the member back, and the form gets the copy again; a page in between (the home page after signing
// in) links back to the form. The copy goes once the post or an inquiry's receipt is shown, when it is put back, after six
// hours, or with the tab. Attached files are not kept. Runs before the web editor (site-ui/editor.js), which starts from
// the restored document.
(() => {
    const KEY = "javaboard-unsent-post";
    const MAX_AGE = 6 * 60 * 60 * 1000;
    const FIELDS = ["title", "content", "contentDoc"];
    const CHOICES = ["secret", "notice"];
    const WAYPOINTS = ["/login", "/challenge"];

    function read() {
        try {
            const kept = JSON.parse(window.sessionStorage.getItem(KEY));
            return kept && typeof kept === "object" && Date.now() - kept.at < MAX_AGE ? kept : null;
        } catch (error) {
            return null;
        }
    }

    function drop() {
        try {
            window.sessionStorage.removeItem(KEY);
        } catch (error) {
            // Storage refused (private mode): nothing was kept.
        }
    }

    function save(form) {
        const kept = { at: Date.now(), action: form.getAttribute("action"), page: location.pathname + location.search,
            fields: {}, choices: {}, parts: [] };
        for (const field of form.elements) {
            if (FIELDS.includes(field.name) || field.name.startsWith("extras[")) {
                kept.fields[field.name] = field.value;
            } else if (/^(poll|giveaway)\./.test(field.name)) {
                kept.parts.push([field.name, field.value]);
            }
        }
        for (const name of CHOICES) {
            const box = form.querySelector(`input[type=checkbox][name=${name}]`);
            if (box) {
                kept.choices[name] = box.checked;
            }
        }
        try {
            window.sessionStorage.setItem(KEY, JSON.stringify(kept));
        } catch (error) {
            // Too large or storage refused: the post is sent as usual.
        }
    }

    function restore(form, kept) {
        for (const [name, value] of Object.entries(kept.fields || {})) {
            const field = form.elements[name];
            if (field && typeof value === "string") {
                field.value = value;
            }
        }
        for (const [name, checked] of Object.entries(kept.choices || {})) {
            const box = form.querySelector(`input[type=checkbox][name=${name}]`);
            if (box) {
                box.checked = checked === true;
            }
        }
        // Shown by site-ui/post-part.js.
        for (const line of form.querySelectorAll(".post-part")) {
            line.querySelector(".post-part-values").replaceChildren(...(kept.parts || [])
                .filter(([name]) => name.startsWith(`${line.dataset.part}.`))
                .map(([name, value]) => Object.assign(document.createElement("input"), { type: "hidden", name, value })));
        }
        const notice = document.createElement("p");
        notice.className = "post-restored rounded-lg border border-amber-200 bg-amber-50 px-3 py-3 text-sm text-amber-800";
        notice.setAttribute("role", "status");
        notice.textContent = form.querySelector("input[type=file]")
            ? "등록하지 못한 글을 되살렸습니다. 첨부 파일은 다시 넣어 주세요."
            : "등록하지 못한 글을 되살렸습니다.";
        form.prepend(notice);
    }

    function linkBack(kept) {
        const content = document.getElementById("content");
        if (!content || typeof kept.page !== "string" || !kept.page.startsWith("/") || kept.page.startsWith("//")) {
            return;
        }
        const notice = document.createElement("p");
        notice.className = "post-unsent mb-4 rounded-lg border border-amber-200 bg-amber-50 px-3 py-3 text-sm text-amber-800";
        notice.setAttribute("role", "status");
        notice.append("등록하지 못한 글이 있습니다. ");
        const link = document.createElement("a");
        link.href = kept.page;
        link.className = "font-semibold underline";
        link.textContent = "이어서 쓰기";
        notice.append(link);
        content.prepend(notice);
    }

    const form = document.querySelector("form[data-keep-post]");
    const kept = read();
    if (!kept) {
        drop();
    }
    if (form) {
        if (kept && kept.action === form.getAttribute("action")) {
            // A form the server sent back with errors already holds what was sent.
            if (!form.querySelector("[role=alert]:not([hidden]), [aria-invalid=true]")) {
                restore(form, kept);
            }
            drop();
        }
        let changed = form.querySelector(".post-restored") !== null;
        let sending = false;
        form.addEventListener("input", () => {
            changed = true;
        });
        // On the document, so the web editor has filled the form first; a submit it held back keeps nothing.
        document.addEventListener("submit", event => {
            if (event.target === form && !event.defaultPrevented) {
                sending = true;
                save(form);
            }
        });
        // Sent by script and not taken (site-ui/upload-progress.js): the form is still here, with changes to lose.
        form.addEventListener("javaboard:unsent", () => {
            sending = false;
            changed = true;
            drop();
        });
        window.addEventListener("beforeunload", event => {
            if (changed && !sending) {
                event.preventDefault();
                event.returnValue = "";
            }
        });
    } else if (kept) {
        // The post, or 상담 문의 without its form: the receipt (board/contact.html).
        if (/^\/boards\/[^/]+\/(\d+|contact)$/.test(location.pathname)) {
            drop();
        } else if (!WAYPOINTS.includes(location.pathname)) {
            linkBack(kept);
        }
    }
})();
