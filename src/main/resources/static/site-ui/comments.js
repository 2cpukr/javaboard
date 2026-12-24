"use strict";

// A post's comments (fragments/comments.html): the place on the page a reader comes to, and what they are writing there.
// The forms open and close in board.js; a photo or a video link in them is comment-media.js.
(() => {
    const section = document.getElementById("comments");
    if (!section) {
        return;
    }
    /** What is left over and under a comment that was come to. */
    const GAP = 24;

    /** Shows the place now, and again when the page or a picture that comes late has pushed it down, until the reader moves. */
    function goTo(show) {
        show();
        const moved = new AbortController();
        for (const type of ["wheel", "touchstart", "pointerdown", "keydown"]) {
            window.addEventListener(type, () => moved.abort(), { once: true, passive: true, signal: moved.signal });
        }
        window.addEventListener("load", show, { once: true, signal: moved.signal });
        // A picture's own event only goes down to it.
        document.addEventListener("load", show, { capture: true, signal: moved.signal });
    }

    /** The keyboard and a screen reader go on from this comment. */
    function startFrom(comment) {
        comment.tabIndex = -1;
        comment.focus({ preventScroll: true });
    }

    /** Takes the #… place out of the address: the browser goes there once more when the page is ready, with the cursor. */
    function leaveOutPlace() {
        history.replaceState(history.state, "", location.pathname + location.search);
    }

    // A link to a comment (?c=12): the server opened the page that holds it. It is shown in the middle of the screen, a
    // reply below the comment it answers when both fit, and tinted for a moment (site.css).
    function comeTo(comment) {
        let first = comment;
        while (first.classList.contains("comment-reply") && first.previousElementSibling) {
            first = first.previousElementSibling;
        }
        goTo(() => {
            const box = comment.getBoundingClientRect();
            const top = first.getBoundingClientRect().top;
            const bothFit = box.bottom - top + 2 * GAP <= window.innerHeight;
            const middle = box.top - (window.innerHeight - box.height) / 2;
            window.scrollBy(0, Math.min(middle, (bothFit ? top : box.top) - GAP));
            startFrom(comment);
        });
        // Opened in another tab, it waits until that tab is looked at.
        const tint = () => comment.classList.add("is-arrived");
        if (document.hidden) {
            document.addEventListener("visibilitychange", tint, { once: true });
        } else {
            tint();
        }
    }

    // Signed in from the line under the comments (its link says data-return-to), or passed the check: on to the text box.
    function comeToWrite() {
        const place = document.getElementById("comment-write");
        // Not on a touch screen: moving the cursor there opens the keyboard over the page.
        const box = window.matchMedia("(hover: hover)").matches ? place?.querySelector("textarea") : null;
        const write = () => box?.focus({ preventScroll: true });
        leaveOutPlace();
        goTo(() => {
            place?.scrollIntoView({ block: "center" });
            write();
        });
        // What signing in opened over the page (new notifications, common.js) has the cursor until it is closed.
        document.querySelector("dialog[open]")?.addEventListener("close", write, { once: true });
    }

    // After deleting a comment the reader stays where they were: what is at its place now goes to the height it had. The
    // server opens the same comment page and says which one is gone (data-deleted).
    const DELETED = "javaboard-comment-deleted";
    window.addEventListener("submit", event => {
        const comment = event.target.querySelector(".comment-delete-button") && event.target.closest(".comment");
        if (event.defaultPrevented || !comment) {
            return;
        }
        const around = [comment, comment.nextElementSibling, comment.previousElementSibling].map(each => each?.id ?? "");
        try {
            sessionStorage.setItem(DELETED, JSON.stringify({ around, top: comment.getBoundingClientRect().top }));
        } catch {
            // No storage in this browser: the top of the comments.
        }
    });
    function stayAt(id) {
        let kept = null;
        try {
            kept = JSON.parse(sessionStorage.getItem(DELETED));
            sessionStorage.removeItem(DELETED);
        } catch {
            // As above.
        }
        if (kept?.around[0] !== `comment-${id}`) {
            return;
        }
        // It is still there when it has replies; else the next one took its place, below the one before (or the last).
        const [itself, next, previous] = kept.around.map(each => document.getElementById(each));
        const here = itself ?? next;
        const above = previous ?? section.querySelector(".comment-list > :last-child");
        if (!here && !above) {
            return;
        }
        leaveOutPlace();
        goTo(() => {
            const now = here ? here.getBoundingClientRect().top : above.getBoundingClientRect().bottom;
            window.scrollBy(0, now - kept.top);
            startFrom(here ?? above);
        });
    }

    // Going back or loading again stays where the reader was, and a refused comment is gone to instead (form-errors.js).
    const arrival = performance.getEntriesByType("navigation")[0]?.type;
    if (arrival !== "reload" && arrival !== "back_forward" && !section.querySelector("textarea[aria-invalid=true]")) {
        const id = new URLSearchParams(location.search).get("c");
        const comment = /^\d+$/.test(id ?? "") ? document.getElementById(`comment-${id}`) : null;
        if (section.dataset.deleted) {
            stayAt(section.dataset.deleted);
        } else if (location.hash === "#comment-write") {
            comeToWrite();
        } else if (comment && !location.hash) {
            comeTo(comment);
        }
    }

    // A comment being written is asked about before it is lost (unsent-text.js): in an open form, changed from what the
    // form began with ("@닉네임 " of a reply is not the writer's) or refused, and not the one sent already, which the
    // browser shows again on the way back (the page's place in the history remembers it).
    const forms = () => [...section.querySelectorAll(".comment-form")];
    function written(form) {
        const box = form.elements.content;
        return !form.hidden && box.value.trim() !== "" && history.state?.sentComment !== form.id
            && (box.value !== box.defaultValue || box.getAttribute("aria-invalid") === "true");
    }
    function rememberSent(id) {
        history.replaceState({ ...history.state, sentComment: id }, "");
    }
    if (forms().length > 0) {
        window.javaboardUnsentText?.({
            boxes: ".comment-form textarea",
            unsent: sending => forms().some(form => form !== sending && written(form)),
            question: sending => sending
                ? `쓰던 ${sending.matches(".comment-form") ? "다른 " : ""}댓글이 지워집니다. 계속할까요?`
                : "쓰던 댓글을 지우고 나갈까요?",
            note: "쓰던 댓글도 지워집니다."
        });
        window.addEventListener("submit", event => {
            if (!event.defaultPrevented && event.target.matches(".comment-form")) {
                rememberSent(event.target.id);
            }
        });
        section.addEventListener("input", event => {
            if (event.target.form && event.target.form.id === history.state?.sentComment) {
                rememberSent(null);
            }
        });
    }
})();
