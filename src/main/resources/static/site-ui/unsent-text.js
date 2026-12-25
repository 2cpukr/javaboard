"use strict";

// Text being written is not lost to a press elsewhere on the page (a post's comments, comments.js; the message window's
// form, messages.js): a link or another form that would leave the page asks first, in a box by what was pressed
// (ask-box.js). A form that asks anyway (data-confirm, common.js) says it in its own question. For its own buttons
// (closing the tab, loading again, back) the browser asks by itself.
// window.javaboardUnsentText({ boxes, unsent, question, note }) starts it for the page:
// - boxes: a selector of the text boxes; after "취소" the cursor goes back to the one written in last
// - unsent(form): whether text would be lost; form is the one about to be sent (its own text is not), or null
// - question(form): what to ask then
// - note: what a data-confirm question adds
// It gives { unsent(), ask(near, leave) } for the page's own ways out: leave() runs once the answer is "확인".
window.javaboardUnsentText = ({ boxes, unsent, question, note = "" }) => {
    // Not on a touch screen: moving the cursor there opens the keyboard over the page.
    const movesCursor = window.matchMedia("(hover: hover)").matches;
    let box = document.activeElement?.matches(boxes) ? document.activeElement : null;
    let leaving = false;
    let asking = false;
    let go;

    const losing = form => !leaving && unsent(form);

    async function ask(near, leave, form = null) {
        go = leave;
        if (asking) {
            return;
        }
        asking = true;
        leaving = await window.askBox(near, question(form));
        asking = false;
        if (leaving) {
            go();
        } else if (movesCursor) {
            // Back to writing where they were.
            box?.focus();
        }
    }

    /** Whether the link opens another page in this window: not a new tab, a download or a place on this page. */
    function opensAnother(link) {
        const [page, place] = link.href.split("#");
        return (!link.target || link.target === "_self") && !link.hasAttribute("download")
            && link.protocol.startsWith("http") && !(place !== undefined && page === location.href.split("#")[0]);
    }

    /** Whether sending the form loads a page (a dialog's own form only closes it). */
    const loadsPage = form => form.getAttribute("method") !== "dialog";

    document.addEventListener("focusin", event => {
        if (event.target.matches?.(boxes)) {
            box = event.target;
        }
    });

    // On the document, after the page's own handlers: what they take over (a member's menu, the message window, a vote
    // sent in place) does not leave the page.
    document.addEventListener("click", event => {
        const link = event.target.closest?.("a[href]");
        if (link && !event.defaultPrevented && !event.ctrlKey && !event.metaKey && !event.shiftKey && !event.altKey
                && opensAnother(link) && losing(null)) {
            event.preventDefault();
            ask(link, () => link.click());
        }
    });
    function askBefore(event) {
        const form = event.target;
        const pressed = event.submitter;
        const asked = form.hasAttribute("data-confirm") && !pressed?.hasAttribute("data-no-confirm");
        if (!event.defaultPrevented && loadsPage(form) && !asked && losing(form)) {
            event.preventDefault();
            ask(pressed ?? form, () => form.requestSubmit(pressed), form);
        }
    }
    document.addEventListener("submit", askBefore);
    // One that is sent in place and then loads the page again (data-act, board.js) is asked about before it is sent.
    document.addEventListener("submit", event => {
        if (event.target.hasAttribute("data-act")) {
            askBefore(event);
        }
    }, true);
    // The form that is sent in the end; one sent from a script (comment-send.js) stays on the page.
    window.addEventListener("submit", event => {
        if (!event.defaultPrevented && loadsPage(event.target)) {
            leaving = true;
        }
    });

    // Sent in place and done (data-act, board.js): the page goes, which its question (data-confirm) has said by then.
    window.addEventListener("javaboard:leaving", event => {
        leaving ||= event.target.hasAttribute("data-confirm");
    });

    // Sent by a script that now loads the answer's page (upload-progress.js).
    window.addEventListener("javaboard:sent", () => {
        leaving = true;
    });

    // Writing on, a comment that was refused (comment-send.js), or back on the page as it was left: it is asked again.
    for (const type of ["input", "javaboard:unsent", "pageshow"]) {
        window.addEventListener(type, () => {
            leaving = false;
        });
    }
    window.addEventListener("beforeunload", event => {
        // Not when a page that is kept for Back opens itself anew after a sign-out (kept-page.js hides it first).
        if (losing(null) && !document.documentElement.hidden) {
            event.preventDefault();
            event.returnValue = "";
        }
    });

    /** What a data-confirm question adds before {@code form} is sent (common.js). */
    window.javaboardUnsentNote = form => losing(form) ? note : "";

    return { unsent: () => losing(null), ask };
};
