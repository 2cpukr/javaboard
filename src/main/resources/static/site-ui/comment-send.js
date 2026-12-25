"use strict";

// A comment, a reply or a change to one (.comment-form) is sent without leaving the page first. The post then opens at the
// comment in place of this page, so "뒤로" goes back to the list with one press however many were written. Refused, or
// without a connection, the page stays and says why, with everything still in its place. When the answer is a page (signed
// out, the check, an error), the browser sends the form itself and shows that one. A photo or a video link that goes with
// the text is comment-media.js, loaded after this.

/**
 * By form, what goes with its text: {@code upload()} sends the comment with its photo and gives the answer like
 * {@code answerTo}, undefined when there is no photo; {@code empty()} takes out what was chosen.
 */
const commentExtras = new WeakMap();

(() => {
    /** Sent within this time, the button keeps its words. */
    const SOON_MS = 400;

    /** Nothing can be changed or sent again while the comment is on its way; gives what ends that. */
    function lock(form) {
        const button = form.querySelector("button[type=submit]");
        const label = button.textContent;
        const at = form.contains(document.activeElement) ? document.activeElement : null;
        form.inert = true;
        const slow = setTimeout(() => {
            button.textContent = "올리는 중…";
        }, SOON_MS);
        return () => {
            clearTimeout(slow);
            button.textContent = label;
            form.inert = false;
            at?.focus({ preventScroll: true });
        };
    }

    /** The server's answer, {address} or {error}; {} when it was not sent, which has been said by then; null for a page. */
    async function answerTo(form) {
        const unlock = lock(form);
        try {
            const uploaded = await commentExtras.get(form)?.upload();
            return uploaded === undefined ? await postInPlace(form) : uploaded;
        } catch {
            window.javaboardToast?.("댓글을 올리지 못했습니다. 연결을 확인하고 다시 시도하세요.", form.querySelector("button[type=submit]"));
            return {};
        } finally {
            unlock();
        }
    }

    const plainly = new WeakSet();

    // On the document, so that the form's own checks (form-errors.js) and the question about another comment being written
    // (comments.js) come first and a submit they held back is left alone.
    document.addEventListener("submit", async event => {
        const form = event.target;
        if (event.defaultPrevented || !form.matches(".comment-form") || plainly.delete(form)) {
            return;
        }
        event.preventDefault();
        if (form.inert) {
            return;
        }
        const answer = await answerTo(form);
        const text = form.elements.content;
        if (!answer) {
            plainly.add(form);
            form.requestSubmit();
        } else if (answer.address) {
            // Nothing of it is left to lose (comments.js), nor to be sent once more from a page come back to.
            text.value = "";
            text.dispatchEvent(new Event("input"));
            commentExtras.get(form)?.empty();
            openSentTo(answer.address);
        } else {
            if (answer.error) {
                const { show, reveal } = window.javaboardFormErrors;
                reveal(show(text, answer.error), text);
            }
            form.dispatchEvent(new CustomEvent("javaboard:unsent", { bubbles: true }));
        }
    });
})();
