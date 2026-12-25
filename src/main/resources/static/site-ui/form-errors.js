"use strict";

// Why a post or a comment is not taken, shown at its box without losing what was written or the files chosen.
// - Too short text is told before it is sent (fragments/form :: minLength names the box, the site's least number of
//   characters that show, counted like MinimumLengths, and the messages), so nothing goes up only to be refused.
// - window.javaboardFormErrors.take(form, html) shows the errors of the form the server sent back in the form on the
//   page (site-ui/upload-progress.js, which sent the files itself); false when there are none in it.
// - window.javaboardFormErrors.show(input, message) and clear(input) put an error at one box and take it away
//   (site-ui/box-check.js), reveal(error, input) brings it into sight (site-ui/comment-send.js); visibleCount(text)
//   counts the characters that show.
// - A comment form that came back with its error is brought into sight with the cursor in it.
// Loaded after the web editor, whose submit handler fills the text box first; it listens on the body, so a submit held
// back here is seen as such by the listeners on the document (post-keep.js, upload-progress.js).
(() => {
    /** Characters that show nothing (HiddenCharacters); unknown ones are left to the server. */
    const HIDDEN = /[\p{Cc}\p{Cf}\p{Co}\p{Cs}\p{Z}\u115F\u1160\u3164\uFFA0\u2800\u17B4\u17B5\u180E]/gu;
    const REFUSED_LOOK = ["border-rose-400", "bg-rose-50"];
    const PLAIN_LOOK = ["border-slate-300", "bg-white"];

    const visibleCount = text => [...text.replace(HIDDEN, "")].length;

    function look(input, refused) {
        input.classList.remove(...(refused ? PLAIN_LOOK : REFUSED_LOOK));
        input.classList.add(...(refused ? REFUSED_LOOK : PLAIN_LOOK));
        input.setAttribute("aria-invalid", String(refused));
    }

    /** The error's id as the server's forms give it: the field's name, or for one of a page's comment forms the box's id. */
    const errorId = input => `${input.form.classList.contains("comment-form") ? input.id : input.name}-error`;

    function clear(input) {
        const id = errorId(input);
        document.getElementById(id)?.remove();
        const others = (input.getAttribute("aria-describedby") ?? "").split(" ").filter(other => other && other !== id);
        if (others.length > 0) {
            input.setAttribute("aria-describedby", others.join(" "));
        } else {
            input.removeAttribute("aria-describedby");
        }
        look(input, false);
    }

    function show(input, message) {
        clear(input);
        const error = document.createElement("p");
        error.id = errorId(input);
        error.className = "text-sm text-rose-700";
        error.setAttribute("role", "alert");
        error.textContent = message;
        if (input.form.classList.contains("comment-form")) {
            // The box shares its row with the button.
            error.classList.add("comment-error", "mt-1");
            input.parentElement.after(error);
        } else {
            // The eye button's wrapper (password-reveal.js) may stand between the box and its field.
            (input.closest(".form-field") ?? input.parentElement).append(error);
        }
        input.setAttribute("aria-describedby", `${input.getAttribute("aria-describedby") ?? ""} ${error.id}`.trim());
        look(input, true);
        return error;
    }

    /** Brings the error into sight and puts the cursor in its box (the web editor's text stands for its hidden box). */
    function reveal(error, input) {
        error.scrollIntoView({ block: "center" });
        const box = input?.hidden ? input.form.querySelector(".rich-input") : input;
        box?.focus({ preventScroll: true });
    }

    document.body.addEventListener("submit", event => {
        if (event.defaultPrevented) {
            return;
        }
        let first = null;
        for (const rule of document.querySelectorAll("[data-min-length-for]")) {
            const input = event.target.querySelector(rule.dataset.minLengthFor);
            if (!input) {
                continue;
            }
            const count = visibleCount(input.value);
            if (count > 0 && count >= Number(rule.dataset.minLength)) {
                clear(input);
                continue;
            }
            const error = show(input, count === 0 ? rule.dataset.empty : rule.dataset.tooShort);
            first ??= [error, input];
        }
        if (first) {
            event.preventDefault();
            reveal(...first);
        }
    });

    function take(form, html) {
        const answer = new DOMParser().parseFromString(html, "text/html").querySelector("form[data-keep-post], form[data-upload]");
        const whole = answer?.querySelector(":scope > [role=alert]");
        const errors = answer ? [...answer.querySelectorAll("[id$='-error']")] : [];
        if (!whole && errors.length === 0) {
            return false;
        }
        form.querySelectorAll(":scope > [role=alert], [id$='-error']").forEach(old => old.remove());
        for (const sent of answer.querySelectorAll("[id][aria-invalid]")) {
            const input = document.getElementById(sent.id);
            if (input) {
                look(input, sent.getAttribute("aria-invalid") === "true");
                const describedBy = sent.getAttribute("aria-describedby");
                if (describedBy) {
                    input.setAttribute("aria-describedby", describedBy);
                } else {
                    input.removeAttribute("aria-describedby");
                }
            }
        }
        let first = null;
        for (const error of errors) {
            // The box the error stands under is the same on both pages.
            const sent = error.parentElement.querySelector(":scope > input[id], :scope > select[id], :scope > textarea[id]")
                ?? answer.querySelector(`[id][aria-describedby~="${error.id}"]`);
            const input = sent && document.getElementById(sent.id);
            if (input) {
                error.setAttribute("role", "alert");
                // A box inside another (a message's receivers, its photos) has its error under the whole field.
                (input.closest(".message-write .form-field") ?? input.parentElement).append(error);
                first ??= [error, input];
            }
        }
        if (whole) {
            form.prepend(whole);
            first = [whole, null];
        }
        if (!first) {
            return false;
        }
        reveal(...first);
        return true;
    }

    window.javaboardFormErrors = { take, show, clear, reveal, visibleCount };

    const refused = document.querySelector(".comment-form textarea[aria-invalid=true]");
    if (refused) {
        // After the browser has gone to the address's #…, which would move the page and the cursor again.
        window.addEventListener("load", () => reveal(document.getElementById(errorId(refused)), refused));
    }
})();
