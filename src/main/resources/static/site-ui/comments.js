"use strict";

// A post's comments (fragments/comments.html): the place on the page a reader comes to, and what they are writing there.
// The forms open and close in board.js; comment-send.js sends them.
(() => {
    const section = document.getElementById("comments");
    if (!section) {
        return;
    }
    /** What is left over and under a comment that was come to. */
    const GAP = 24;

    /**
     * Shows the place now, and again when the page or a picture that comes late has pushed it away, until the reader moves:
     * scrolls as far as {@code away()} says, then calls {@code arrived()}.
     */
    function goTo(place, away, arrived) {
        const moved = new AbortController();
        const { signal } = moved;
        const where = () => ({ scrolled: window.scrollY, onPage: window.scrollY + place.getBoundingClientRect().top });
        let last;
        const go = () => {
            const distance = away();
            // Not when it is at its place: that would stop a smooth way to the top the reader has just begun.
            if (Math.abs(distance) >= 1) {
                window.scrollBy(0, distance);
            }
            arrived();
            last = where();
        };
        // What comes late pushes the place along the page, and the browser scrolls along by no more than that. Any other
        // scrolling is the reader's, also in ways that are no event of theirs (a phone's button to the top).
        const look = () => {
            const now = where();
            const pushed = now.onPage - last.onPage;
            const scrolled = now.scrolled - last.scrolled;
            if (scrolled < Math.min(pushed, 0) - 1 || scrolled > Math.max(pushed, 0) + 1) {
                moved.abort();
            }
            last = now;
        };
        const again = () => {
            look();
            if (!signal.aborted) {
                go();
            }
        };
        go();
        window.addEventListener("scroll", look, { passive: true, signal });
        window.addEventListener("load", again, { once: true, signal });
        // A picture's own event only goes down to it.
        document.addEventListener("load", again, { capture: true, signal });
        for (const type of ["wheel", "touchstart", "pointerdown", "keydown"]) {
            window.addEventListener(type, () => moved.abort(), { once: true, passive: true, signal });
        }
    }

    /** How far a box is from the middle of the screen. */
    const fromMiddle = box => box.top - (window.innerHeight - box.height) / 2;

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
        goTo(comment, () => {
            const box = comment.getBoundingClientRect();
            const top = first.getBoundingClientRect().top;
            const bothFit = box.bottom - top + 2 * GAP <= window.innerHeight;
            return Math.min(fromMiddle(box), (bothFit ? top : box.top) - GAP);
        }, () => startFrom(comment));
        // Opened in another tab, it waits until that tab is looked at.
        const tint = () => comment.classList.add("is-arrived");
        if (document.hidden) {
            document.addEventListener("visibilitychange", tint, { once: true });
        } else {
            tint();
        }
    }

    // From one new comment to the next (read-posts.js): shown the same way.
    window.javaboardComeToComment = comeTo;

    // A comment shown apart from the others (a question's chosen answer) leads to its place among them; on another comment page
    // the link's own address (?c=) does.
    document.querySelector("a[data-to-comment]")?.addEventListener("click", event => {
        const comment = document.getElementById(`comment-${event.currentTarget.dataset.toComment}`);
        if (comment && !event.ctrlKey && !event.metaKey && !event.shiftKey) {
            event.preventDefault();
            comment.classList.remove("is-arrived");
            comeTo(comment);
        }
    });

    // Signed in from the line under the comments (its link says data-return-to), or passed the check: on to the text box.
    function comeToWrite(place) {
        // Not on a phone: moving the cursor there opens the keyboard over the page.
        const box = window.javaboardMovesCursor() ? place.querySelector("textarea") : null;
        const write = () => box?.focus({ preventScroll: true });
        leaveOutPlace();
        goTo(place, () => fromMiddle(place.getBoundingClientRect()), write);
        // What signing in opened over the page (new notifications, common.js) has the cursor until it is closed.
        document.querySelector("dialog[open]")?.addEventListener("close", write, { once: true });
    }

    // "댓글 쓰기" beside the title of the comments, on a phone: to the text box, ready to type in.
    section.querySelector(".to-comment-box")?.addEventListener("click", event => {
        const box = document.querySelector("#comment-write .comment-form:not([hidden]) textarea");
        if (!box) {
            if (window.javaboardCommentWait(event.currentTarget)) {
                event.preventDefault();
            }
            return;
        }
        event.preventDefault();
        window.javaboardFormErrors.reveal(box, box);
    });

    // After deleting a comment (board.js, data-act) the reader stays where they were: what is at its place now goes to the
    // height it had.
    const DELETED = "javaboard-comment-deleted";
    window.addEventListener("javaboard:leaving", event => {
        const comment = event.target.querySelector(".comment-delete-button") && event.target.closest(".comment");
        if (!comment) {
            return;
        }
        const around = [comment, comment.nextElementSibling, comment.previousElementSibling].map(each => each?.id ?? "");
        try {
            sessionStorage.setItem(DELETED, JSON.stringify({ post: location.pathname, around, top: comment.getBoundingClientRect().top }));
        } catch {
            // No storage in this browser: the top of the page.
        }
    });
    /** The comment just deleted from this post: what was around it and how high it stood; null when there is none. */
    function takeDeleted() {
        try {
            const kept = JSON.parse(sessionStorage.getItem(DELETED));
            sessionStorage.removeItem(DELETED);
            return kept?.post === location.pathname ? kept : null;
        } catch {
            return null;
        }
    }
    function stayAt(kept) {
        // It is still there when it has replies; else the next one took its place, below the one before (or the last).
        const [itself, next, previous] = kept.around.map(each => document.getElementById(each));
        const here = itself ?? next;
        const nearest = here ?? previous ?? section.querySelector(".comment-list > :last-child");
        if (!nearest) {
            return;
        }
        leaveOutPlace();
        goTo(nearest, () => {
            const box = nearest.getBoundingClientRect();
            return (here ? box.top : box.bottom) - kept.top;
        }, () => startFrom(nearest));
    }

    // Going back or loading again stays where the reader was, and a refused comment is gone to instead (form-errors.js).
    const arrival = performance.getEntriesByType("navigation")[0]?.type;
    if (arrival !== "reload" && arrival !== "back_forward" && !section.querySelector("textarea[aria-invalid=true]")) {
        const id = new URLSearchParams(location.search).get("c");
        const comment = /^\d+$/.test(id ?? "") ? document.getElementById(`comment-${id}`) : null;
        const write = document.getElementById("comment-write");
        const deleted = takeDeleted();
        if (deleted) {
            stayAt(deleted);
        } else if (write && location.hash === "#comment-write") {
            comeToWrite(write);
        } else if (comment && !location.hash) {
            comeTo(comment);
        }
    }

    // A comment being written is asked about before it is lost (unsent-text.js): in an open form, changed from what the
    // form began with ("@닉네임 " of a reply is not the writer's), with its photo or video changed (comment-media.js) or refused.
    const forms = () => [...section.querySelectorAll(".comment-form")];
    function written(form) {
        const box = form.elements.content;
        return !form.hidden && box.value.trim() !== ""
            && (box.value !== box.defaultValue || form.hasAttribute("data-media-changed") || box.getAttribute("aria-invalid") === "true");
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
    }
})();
