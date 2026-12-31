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
    // Not the writer's own text: what the box begins with (comments.js).
    form.querySelector("textarea").defaultValue = button.dataset.replyStart ?? "";
    // Who reads it once it is secret; an answer to a secret comment starts secret, so that nothing is told to all by mistake.
    const note = form.querySelector(".comment-secret-note");
    if (note && button.dataset.secretNote) {
        note.textContent = button.dataset.secretNote;
    }
    const secret = form.querySelector("input[name=secret]");
    if (secret) {
        secret.defaultChecked = button.dataset.secret === "true";
    }
    form.hidden = true;
    comment.append(form);
    window.javaboardCharCount?.(form);
    window.javaboardCommentMedia?.(form);
    return form;
}

/** Whether the reader may not comment yet; the button they pressed then says why, as where the comment box stands. */
window.javaboardCommentWait = button => {
    const wait = document.querySelector("#comment-write .write-wait");
    if (wait) {
        window.javaboardToast?.(["span > span", ".write-wait-until"].map(part => wait.querySelector(part).textContent.replace(/\s+/g, " ").trim()), button);
    }
    return Boolean(wait);
};

// What cannot be done now (수정 on a post others answered) says why where it is pressed.
for (const button of document.querySelectorAll("button[data-refused]")) {
    button.addEventListener("click", () => window.javaboardToast?.(button.dataset.refused, button));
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
        if (!target && window.javaboardCommentWait(button)) {
            return;
        }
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

// "…" on a phone of a comment: the actions beside it that people use less show while it is open
// (.more-button in phone-sheet.css); without this script all of them show.
for (const more of document.querySelectorAll(".more-button")) {
    more.hidden = false;
    more.addEventListener("click", () => more.setAttribute("aria-expanded", String(more.getAttribute("aria-expanded") !== "true")));
}

// The box for a new comment is one line on a phone until it is written in (.is-folded in phone-sheet.css). It stays open
// then: closed by a press on its own buttons, it would move them away from under the finger.
(() => {
    const form = document.querySelector("#comment-write > .comment-form");
    const box = form?.querySelector("textarea");
    if (box && box.value === "" && box.getAttribute("aria-invalid") !== "true") {
        form.classList.add("is-folded");
        form.addEventListener("focusin", () => form.classList.remove("is-folded"), {once: true});
        form.addEventListener("input", () => form.classList.remove("is-folded"), {once: true});
    }
})();

// A box closed to a member who may not write yet (fragments/form :: writeWait) opens by itself when they may; the last
// minute is counted down.
for (const note of document.querySelectorAll(".write-wait")) {
    const opens = Date.now() + Number(note.dataset.wait);
    const form = document.querySelector("#comment-write > .comment-form, #line-form");
    let timer = 0;
    const look = () => {
        clearTimeout(timer);
        const left = opens - Date.now();
        if (left <= 0) {
            document.removeEventListener("visibilitychange", look);
            (form.matches(".line-form") ? note.parentElement : note).remove();
            form.hidden = false;
            return;
        }
        if (left < 60_000) {
            note.querySelector("b").textContent = `${Math.ceil(left / 1000)}초 뒤에`;
        }
        timer = setTimeout(look, left < 60_000 ? left % 1000 || 1000 : Math.min(left - 59_999, 3_600_000));
    };
    look();
    // A computer that slept wakes with its timers late.
    document.addEventListener("visibilitychange", look);
}

// Forms marked data-in-place (members only) are sent, with the pressed button, without loading the page again. Anything
// unexpected (signed out, no answer) gives null: the form is then posted the plain way, which says why.
async function sendInPlace(form, button) {
    try {
        return await postInPlace(form, button);
    } catch {
        return null;
    }
}

/** The answer to the form sent in place; throws without a connection. */
async function postInPlace(form, button) {
    const body = new FormData(form);
    if (button?.name) {
        body.set(button.name, button.value);
    }
    const response = await fetch(form.action, {
        method: "POST", body, credentials: "same-origin", headers: {Accept: "application/json"}
    });
    return inPlaceAnswer(await response.text());
}

/** The answer of an address that is sent to in place, or null for an error page's (as JSON it carries the time). */
function inPlaceAnswer(text) {
    try {
        const answer = JSON.parse(text);
        return answer.timestamp ? null : answer;
    } catch {
        return null;
    }
}

/**
 * Opens the post a comment was sent to, in place of the page of that post which sent it, so that "뒤로" does not go through
 * it; a page of a member's collection stays behind it.
 */
function openSentTo(address) {
    const samePost = new URL(address, location.href).pathname === location.pathname;
    location[samePost ? "replace" : "assign"](address);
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
// the outcome shows as a toast and a refusal above the buttons. The counts are under the title.
(() => {
    const form = document.querySelector("#votes form[data-in-place]");
    if (!form) {
        return;
    }
    const error = document.querySelector(".vote-error");
    const buttons = {UP: form.querySelector(".vote-up"), DOWN: form.querySelector(".vote-down")};
    const counts = {UP: document.querySelector("article > header .vote-up-count"), DOWN: document.querySelector("article > header .vote-down-count")};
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

// A post's 스크랩 buttons (board/view.html #scrap, and a phone's over the post: fragments/phone-top): kept or taken back
// where the reader is.
(() => {
    const form = document.querySelector("#scrap[data-in-place]");
    if (!form) {
        return;
    }
    const buttons = document.querySelectorAll("#scrap .scrap-button, .scrap-top");
    const error = document.querySelector(".scrap-error");
    let busy = false;
    form.addEventListener("submit", async (event) => {
        event.preventDefault();
        if (busy) {
            return;
        }
        busy = true;
        const pressed = event.submitter;
        const result = await sendInPlace(form);
        busy = false;
        if (!result?.message && !result?.error) {
            form.submit();
            return;
        }
        error.hidden = !result.error;
        error.textContent = result.error || "";
        if (result.message) {
            for (const button of buttons) {
                const word = button.querySelector("[data-on]");
                button.dataset.scrapped = String(result.scrapped);
                word.textContent = result.scrapped ? word.dataset.on : word.dataset.off;
            }
            form.action = result.scrapped ? form.dataset.remove : form.dataset.add;
            window.javaboardToast?.(result.message, pressed);
        } else if (pressed?.matches(".scrap-top")) {
            // The line that says so is far below.
            window.javaboardToast?.(result.error, pressed);
        }
    });
})();

// Forms marked data-act (삭제, and what a board manager does with a report or a question) are sent where the reader is.
// What cannot be done ("답글이 달린 글은 삭제할 수 없습니다.") is said beside the pressed button and the page stays; once done it
// is loaded again at the same place, or opened at the answer's address (a comment's buttons: CommentController, comments.js).
// data-act="leave" is 삭제 on the post's own page: on to the list its "목록" opens, which says so (?deleted; an address of its
// own, so never a copy the browser fetched before the post was gone, PrefetchRules).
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
            // The page stays, with the text being written (unsent-text.js).
            form.dispatchEvent(new CustomEvent("javaboard:unsent", {bubbles: true}));
            return;
        }
        // The page goes now, with the text being written that its question named (unsent-text.js).
        form.dispatchEvent(new CustomEvent("javaboard:leaving", {bubbles: true}));
        if (result?.address) {
            openSentTo(result.address);
        } else if (!result?.message) {
            postPlainly(form, button);
        } else if (form.dataset.act === "leave") {
            const [list] = document.querySelector("a.list-button").href.split("#");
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

// A board manager's "복사·이동" on a post asks where to in a box by the button (ask-box.js), so that the post stays in view.
// Its values are those of the page the link opens (board/copy.html), which still opens when the box cannot be made. A
// refusal ("답글이 달린 글은 이동할 수 없습니다.") is said beside the button; once done the post opens at its new place.
document.querySelector("a.copy-link")?.addEventListener("click", async event => {
    const link = event.currentTarget;
    if (event.ctrlKey || event.metaKey || event.shiftKey || event.altKey) {
        return;
    }
    event.preventDefault();
    if (link.dataset.busy) {
        return;
    }
    link.dataset.busy = "true";
    try {
        const form = await copyFields(link.href);
        if (!form) {
            location.assign(link.href);
            return;
        }
        const title = form.dataset.title;
        if (!await window.askBox(link, title, {fields: form, note: window.javaboardUnsentNote?.(form)})) {
            return;
        }
        const result = await sendInPlace(form);
        if (result?.error) {
            window.javaboardToast?.(result.error, link);
        } else if (!result?.address) {
            location.assign(link.href);
        } else {
            // The box said that a comment being written goes too (unsent-text.js).
            window.dispatchEvent(new Event("javaboard:sent"));
            // A moved post is no longer here to come back to.
            location[new FormData(form).get("move") === "true" ? "replace" : "assign"](result.address);
        }
    } finally {
        delete link.dataset.busy;
    }
});

/** The form of the 복사·이동 page at the address, with only its fields and in the box's look; null when it did not open. */
async function copyFields(address) {
    let page;
    try {
        const response = await fetch(address, {credentials: "same-origin", headers: {Accept: "text/html"}});
        page = new DOMParser().parseFromString(await response.text(), "text/html");
    } catch {
        return null;
    }
    const sent = page.querySelector("form.copy-form");
    if (!sent) {
        return null;
    }
    const form = document.createElement("form");
    form.method = "post";
    form.action = sent.getAttribute("action");
    form.dataset.title = page.querySelector(".copy-target").textContent;
    const board = sent.querySelector("select");
    board.className = "ask-box-select";
    board.setAttribute("aria-label", "게시판");
    const modes = sent.querySelector(".copy-mode");
    modes.className = "ask-box-choices";
    for (const part of modes.querySelectorAll("label, input")) {
        part.removeAttribute("class");
    }
    form.append(...sent.querySelectorAll("input[type=hidden]"), board, modes);
    return form;
}

// A post page the browser fetched before the click (PrefetchRules) was drawn without counting its view: it says so
// with data-seen, the address told once the page is really shown (scripts run only then; a prerendered page waits).
(() => {
    const address = document.querySelector("script[data-seen]")?.dataset.seen;
    if (address && navigator.sendBeacon) {
        window.javaboardWhenShown(() => navigator.sendBeacon(address));
    }
})();

// "목록" on a post opens the list as the reader left it: the board's own at its page, category and search, the managers'
// 신고 관리 and 답변 대기, or 최근 게시글 (/recent, at its page) and 인기글 (/popular). A post has one address wherever it is opened from (so the browser
// knows a read one, and one copy is kept), so this tab remembers the list while the reader goes on to another post
// of the board, writes a comment or signs in. From anywhere else it is the first page. A board with its list under the post
// ("under") has the page and search in the post's address: there only the other lists are remembered, until the reader
// opens another post of the one under it. On a phone the list opens at this post, not at its top, which is screens away
// (.article-row:target in site.css).
window.javaboardWhenShown(() => {
    const buttons = document.querySelectorAll("a[data-list-button]");
    if (buttons.length === 0) {
        return;
    }
    const KEY = "javaboard-list";
    const under = buttons[0].dataset.listButton === "under";
    const list = buttons[0].pathname;
    const [login, ...others] = ["/login", "/recent", "/popular"].map(page => list.replace(/\/boards\/.*/, page));
    const lists = [...(under ? [] : [list]), `${list}/reports`, `${list}/waiting`, ...others];
    const came = new URL(document.referrer || "about:blank");
    const path = came.origin === location.origin ? came.pathname : "";
    const post = path.match(/.*\/boards\/[^/]+\/\d+/)?.[0] ?? "";
    const goingOn = path === login || (under ? post === location.pathname : post.startsWith(`${list}/`));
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
    const phone = window.matchMedia("(max-width: 1023px)");
    buttons.forEach(button => button.addEventListener("click", () => {
        button.hash = phone.matches ? `post-${location.pathname.split("/").pop()}` : "";
    }));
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
