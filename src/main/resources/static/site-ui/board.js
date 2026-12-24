"use strict";

// Board pages (forms marked data-confirm ask first: site-ui/common.js).
// Buttons marked data-toggle (a comment's "답글" and "수정", a one-line post's "수정" and "취소") open and close the form with that id.
// A comment's reply form is not on the page until "답글" is pressed (one copy in template#reply-form instead of a hidden
// form under every comment): it is made then, under that comment, and stays there with what was typed.
const replyTemplate = document.getElementById("reply-form");

/** The reply form of the button's comment (data-reply-to), closed; null when the page takes no replies. */
function newReplyForm(button) {
    const form = replyTemplate?.content.querySelector("form")?.cloneNode(true);
    const comment = button.closest(".comment");
    if (!form || !comment) {
        return null;
    }
    for (const element of [form, ...form.querySelectorAll("*")]) {
        for (const name of ["id", "for", "aria-controls", "data-char-count-for"]) {
            const value = element.getAttribute(name);
            if (value) {
                element.setAttribute(name, value.replace("reply-form-new", button.dataset.toggle));
            }
        }
    }
    form.querySelector("input[name=parentId]").value = button.dataset.replyTo;
    form.querySelector("textarea").value = button.dataset.replyStart ?? "";
    form.hidden = true;
    comment.append(form);
    window.javaboardCharCount?.(form);
    window.javaboardCommentMedia?.(form);
    return form;
}

for (const button of document.querySelectorAll("button[data-toggle]")) {
    let target = document.getElementById(button.dataset.toggle);
    const made = Boolean(target);
    if (!made && !(replyTemplate && button.dataset.replyTo)) {
        continue;
    }
    if (made) {
        button.setAttribute("aria-controls", target.id);
    }
    button.setAttribute("aria-expanded", String(made && !target.hidden));
    button.addEventListener("click", () => {
        target ??= newReplyForm(button);
        if (!target) {
            return;
        }
        button.setAttribute("aria-controls", target.id);
        target.hidden = !target.hidden;
        button.setAttribute("aria-expanded", String(!target.hidden));
        if (!target.hidden) {
            const field = target.querySelector("textarea, input[type=text]");
            field?.focus();
            // A reply's form starts with "@닉네임 ": type after it.
            field?.setSelectionRange(field.value.length, field.value.length);
        }
    });
}

// A link to a comment (?c=12): the server opened the page that holds it, and the screen goes to it here, like the
// browser does for a #… address (the keyboard goes on from it too). The address keeps the one number. Going back or
// loading again stays where the reader was, and a refused comment form is gone to instead (site-ui/form-errors.js).
(() => {
    const id = new URLSearchParams(location.search).get("c");
    const comment = /^\d+$/.test(id ?? "") ? document.getElementById(`comment-${id}`) : null;
    const arrival = performance.getEntriesByType("navigation")[0]?.type;
    if (!comment || location.hash || arrival === "reload" || arrival === "back_forward"
        || document.querySelector(".comment-form textarea[aria-invalid=true]")) {
        return;
    }
    const address = location.href;
    location.replace(`#${comment.id}`);
    history.replaceState(history.state, "", address);
    // Pictures loaded above it push it down: once more when all is there, unless the reader has moved already.
    if (document.readyState !== "complete") {
        const moved = new AbortController();
        for (const type of ["wheel", "touchstart", "pointerdown", "keydown"]) {
            window.addEventListener(type, () => moved.abort(), {once: true, passive: true, signal: moved.signal});
        }
        window.addEventListener("load", () => {
            comment.scrollIntoView();
            moved.abort();
        }, {once: true, signal: moved.signal});
    }
})();

// A post's 추천/비추천 buttons (board/view.html #votes, form marked data-in-place for members): the vote is sent asking
// for JSON, then each button's pressed look (data-on / data-off classes), aria-pressed and count are set from the
// answer, the outcome shows as a toast and a refusal under the buttons. Anything unexpected falls back to posting the form.
(() => {
    const form = document.querySelector("#votes form[data-in-place]");
    if (!form) {
        return;
    }
    const section = form.closest("#votes");
    const error = section.querySelector(".vote-error");
    const buttons = {UP: form.querySelector(".vote-up"), DOWN: form.querySelector(".vote-down")};
    const counts = {UP: form.querySelector(".vote-up-count"), DOWN: form.querySelector(".vote-down-count")};
    let busy = false;

    // The plain way: the form posted with the pressed button's type, loading the page again.
    function post(button) {
        const type = document.createElement("input");
        type.type = "hidden";
        type.name = "type";
        type.value = button.value;
        form.append(type);
        form.submit();
    }

    function show(votes) {
        for (const type of ["UP", "DOWN"]) {
            const button = buttons[type];
            if (!button) {
                continue;
            }
            const pressed = votes.mine === type;
            button.classList.remove(...button.dataset.on.split(" "), ...button.dataset.off.split(" "));
            button.classList.add(...(pressed ? button.dataset.on : button.dataset.off).split(" "));
            button.setAttribute("aria-pressed", String(pressed));
            counts[type].textContent = String(type === "UP" ? votes.recommends : votes.disrecommends);
        }
    }

    form.addEventListener("submit", async (event) => {
        const button = event.submitter;
        if (!button || !button.value) {
            return;
        }
        event.preventDefault();
        if (busy) {
            return;
        }
        busy = true;
        const body = new FormData(form);
        body.set("type", button.value);
        try {
            const response = await fetch(form.action, {
                method: "POST", body, credentials: "same-origin", headers: {Accept: "application/json"}
            });
            const result = response.headers.get("Content-Type")?.includes("json") ? await response.json() : null;
            if (!result || (!result.votes && !result.error)) {
                post(button);
                return;
            }
            error.hidden = !result.error;
            error.textContent = result.error || "";
            if (result.votes) {
                show(result.votes);
            }
            if (result.message) {
                window.javaboardToast?.(result.message, button);
            }
        } catch {
            post(button);
        } finally {
            busy = false;
        }
    });
})();

// A post page the browser fetched before the click (PrefetchRules) was drawn without counting its view: it says so
// with data-seen, the address told once the page is really shown (scripts run only then; a prerendered page waits).
(() => {
    const address = document.querySelector("script[data-seen]")?.dataset.seen;
    if (!address || !navigator.sendBeacon) {
        return;
    }
    const report = () => navigator.sendBeacon(address);
    if (document.prerendering) {
        document.addEventListener("prerenderingchange", report, { once: true });
    } else {
        report();
    }
})();

// "개인정보 보기" of a 상담 문의 (fragments/skin.html, form marked data-personal-view, the board's managers): the hidden
// name and contact are asked for (each sight is recorded, so only on a press) and put in place of the masked ones.
(() => {
    const form = document.querySelector("form[data-personal-view]");
    if (!form) {
        return;
    }
    const button = form.querySelector("button");
    const error = form.querySelector("[role=alert]");
    button.hidden = false;
    form.addEventListener("submit", async (event) => {
        event.preventDefault();
        if (button.disabled) {
            return;
        }
        button.disabled = true;
        error.hidden = true;
        let result = null;
        try {
            const response = await fetch(form.action, {
                method: "POST", body: new FormData(form), credentials: "same-origin", headers: {Accept: "application/json"}
            });
            result = response.headers.get("Content-Type")?.includes("json") ? await response.json() : null;
        } catch {
            // Said below.
        }
        if (!result?.values) {
            error.textContent = result?.error || "불러오지 못했습니다. 잠시 후 다시 시도하세요.";
            error.hidden = false;
            button.disabled = false;
            return;
        }
        const fields = document.querySelectorAll(".skin-values [data-personal]");
        fields.forEach((field, index) => {
            field.textContent = result.values[index] ?? field.textContent;
        });
        const author = document.querySelector(".article-author .member-nick");
        if (author && result.author) {
            author.textContent = result.author;
            author.title = result.author;
        }
        // The pressed button goes away: a keyboard or screen reader goes on from what it showed.
        const last = fields[fields.length - 1];
        last.tabIndex = -1;
        last.focus();
        form.remove();
    });
})();
