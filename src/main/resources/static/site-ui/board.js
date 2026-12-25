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

// Forms marked data-in-place (members only) are sent, with the pressed button, without loading the page again. Anything
// unexpected (signed out, no answer) gives null: the form is then posted the plain way, which says why.
async function sendInPlace(form, button) {
    const body = new FormData(form);
    if (button?.name) {
        body.set(button.name, button.value);
    }
    try {
        const response = await fetch(form.action, {
            method: "POST", body, credentials: "same-origin", headers: {Accept: "application/json"}
        });
        return response.headers.get("Content-Type")?.includes("json") ? await response.json() : null;
    } catch {
        return null;
    }
}

/** The plain way: the form posted with the pressed button, loading a page. */
function postPlainly(form, button) {
    if (button?.name) {
        const pressed = document.createElement("input");
        pressed.type = "hidden";
        pressed.name = button.name;
        pressed.value = button.value;
        form.append(pressed);
    }
    form.submit();
}

/** Shows the button pressed or not: its look (data-on / data-off classes) and aria-pressed. */
function showPressed(button, pressed) {
    button.classList.remove(...button.dataset.on.split(" "), ...button.dataset.off.split(" "));
    button.classList.add(...(pressed ? button.dataset.on : button.dataset.off).split(" "));
    button.setAttribute("aria-pressed", String(pressed));
}

// A post's 추천/비추천 buttons (board/view.html #votes): each button's pressed look and count are set from the answer,
// the outcome shows as a toast and a refusal under the buttons.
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

    function show(votes) {
        for (const type of ["UP", "DOWN"]) {
            if (buttons[type]) {
                showPressed(buttons[type], votes.mine === type);
                counts[type].textContent = String(type === "UP" ? votes.recommends : votes.disrecommends);
            }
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
        const result = await sendInPlace(form, button);
        busy = false;
        if (!result?.votes && !result?.error) {
            postPlainly(form, button);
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
    });
})();

// A post's 스크랩 button (board/view.html #scrap): kept or taken back where the reader is.
(() => {
    const form = document.querySelector("#scrap[data-in-place]");
    if (!form) {
        return;
    }
    const button = form.querySelector(".scrap-button");
    const error = document.querySelector(".scrap-error");
    let busy = false;
    form.addEventListener("submit", async (event) => {
        event.preventDefault();
        if (busy) {
            return;
        }
        busy = true;
        const result = await sendInPlace(form);
        busy = false;
        if (!result?.message && !result?.error) {
            form.submit();
            return;
        }
        error.hidden = !result.error;
        error.textContent = result.error || "";
        if (result.message) {
            showPressed(button, result.scrapped);
            form.action = result.scrapped ? form.dataset.remove : form.dataset.add;
            window.javaboardToast?.(result.message, button);
        }
    });
})();

// Forms marked data-act (삭제, and what a board manager does with a report) are sent where the reader is. What cannot be
// done ("답글이 달린 글은 삭제할 수 없습니다.") is said beside the pressed button and the page stays; once done it is loaded again
// at the same place. data-act="leave" is 삭제 on the post's own page: on to the list its "목록" opens, which says so
// (?deleted; an address of its own, so never a copy the browser fetched before the post was gone, PrefetchRules).
for (const form of document.querySelectorAll("form[data-act]")) {
    let busy = false;
    form.addEventListener("submit", async (event) => {
        // A form that asks first (data-confirm, common.js) comes here again once the reader agrees.
        if (event.defaultPrevented) {
            return;
        }
        event.preventDefault();
        if (busy) {
            return;
        }
        busy = true;
        const button = event.submitter;
        const result = await sendInPlace(form, button);
        if (result?.error) {
            window.javaboardToast?.(result.error, button);
            busy = false;
        } else if (!result?.message) {
            postPlainly(form, button);
        } else if (form.dataset.act === "leave") {
            const list = document.querySelector("a.list-button").href;
            location.replace(`${list}${list.includes("?") ? "&" : "?"}deleted`);
        } else {
            const here = new URL(location.href);
            here.searchParams.delete("deleted");
            history.replaceState(history.state, "", here);
            window.javaboardToastNext?.(result.message);
            location.reload();
        }
    });
}

/** Runs at once, or once a page drawn ahead of the click is really shown. */
function whenShown(run) {
    if (document.prerendering) {
        document.addEventListener("prerenderingchange", run, {once: true});
    } else {
        run();
    }
}

// A post page the browser fetched before the click (PrefetchRules) was drawn without counting its view: it says so
// with data-seen, the address told once the page is really shown (scripts run only then; a prerendered page waits).
(() => {
    const address = document.querySelector("script[data-seen]")?.dataset.seen;
    if (address && navigator.sendBeacon) {
        whenShown(() => navigator.sendBeacon(address));
    }
})();

// "목록" on a post opens the list as the reader left it: its page, category and search, or the managers' 신고 관리 and 답변
// 대기. A post has one address wherever it is opened from (so the browser knows a read one, and one copy is kept), so this
// tab remembers the list while the reader goes on to another post of the board, writes a comment or signs in. From
// anywhere else it is the first page.
whenShown(() => {
    const buttons = document.querySelectorAll("a[data-list-button]");
    if (buttons.length === 0) {
        return;
    }
    const KEY = "javaboard-list";
    const list = buttons[0].pathname;
    const lists = [list, `${list}/reports`, `${list}/waiting`];
    const came = new URL(document.referrer || "about:blank");
    const path = came.origin === location.origin ? came.pathname : "";
    const goingOn = path === list.replace(/\/boards\/.*/, "/login")
        || path.startsWith(list) && /^\/\d/.test(path.slice(list.length));
    try {
        if (lists.includes(path)) {
            came.searchParams.delete("deleted");
            sessionStorage.setItem(KEY, path + came.search);
        } else if (!goingOn) {
            sessionStorage.removeItem(KEY);
        }
        const kept = sessionStorage.getItem(KEY);
        if (lists.includes(kept?.split("?")[0])) {
            buttons.forEach(button => {
                button.href = kept;
            });
        }
    } catch {
        // No storage in this browser: the first page.
    }
});

// A comment's box grows with what is written (field-sizing in site.css); here for browsers that do not know it.
if (!CSS.supports("field-sizing", "content")) {
    for (const type of ["input", "focusin"]) {
        document.addEventListener(type, ({target}) => {
            if (target.matches?.(".comment-form textarea")) {
                target.style.height = "auto";
                target.style.height = `${target.scrollHeight + target.offsetHeight - target.clientHeight}px`;
            }
        });
    }
}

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
        const result = await sendInPlace(form);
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
