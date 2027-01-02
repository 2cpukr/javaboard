"use strict";

// Why a post or a comment is not taken, shown at its box without losing what was written or the files chosen.
// - Too short text is told before it is sent (fragments/form :: minLength names the box, the site's least number of
//   characters that show, counted like MinimumLengths, and the messages), so nothing goes up only to be refused.
// - window.javaboardFormErrors.take(form, html) shows the errors of the form the server sent back in the form on the
//   page (site-ui/upload-progress.js, which sent the files itself); false when there are none in it.
// - window.javaboardFormErrors.show(input, message) and clear(input) put an error at one box and take it away
//   (site-ui/box-check.js), reveal(error, input) brings it into sight (site-ui/comment-send.js); visibleCount(text)
//   counts the characters that show.
// - place(form, fields) shows the reasons of an answer (SentAnswer.fields, by name) each at its box, the first brought into
//   sight; false when one has no box.
// What is said here is shown in a small box under the one the cursor is in, and goes once it is changed (field-refusals.js).
// - A post that came back with its errors has the first brought into sight, with the cursor in its box: it would be far below
//   the window. Other forms: common.js.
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

    /** The error's id as the server's forms give it: the field's name, or the box's id for one of a page's comment forms and
        for a form in a window, whose names the page may have too. */
    const errorId = input => `${input.form.matches(".comment-form, dialog form") && input.id || input.name}-error`;

    /** Where the box's error stands, under its whole field: the box may be inside another (a post's text with its count, a
        message's receivers, the eye button of password-reveal.js). */
    const field = input => input.closest(".form-field, [data-field]") ?? input.parentElement;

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
        if (input.form.classList.contains("comment-form") && input.closest(".comment-box")) {
            // The box shares its row with the button.
            error.classList.add("comment-error", "mt-1");
            input.closest(".comment-box").parentElement.after(error);
        } else {
            field(input).append(error);
        }
        input.setAttribute("aria-describedby", `${input.getAttribute("aria-describedby") ?? ""} ${error.id}`.trim());
        look(input, true);
        return error;
    }

    /** Puts the cursor in the box of the error, in sight (the web editor's text stands for its hidden box). */
    function reveal(error, input) {
        const box = input?.hidden ? input.form.querySelector(".rich-input")
            : input && input.getClientRects().length === 0 ? field(input).querySelector(".when-box") : input;
        const shown = box ?? error;
        if (shown.offsetHeight > window.innerHeight / 2) {
            window.scrollBy(0, shown.getBoundingClientRect().top - window.innerHeight / 3); // A long text: where it begins.
        } else {
            shown.scrollIntoView({ block: "center" });
        }
        box?.focus({ preventScroll: true });
    }

    /** The boxes of this name as the server gives it: "title", "options[1]", "options" for the empty ones of several, or a group of them (data-field="conditions"). */
    function boxesOf(form, name) {
        const [, plain, at] = name.match(/^(.*?)(?:\[(\d+)\])?$/);
        const boxes = [...form.querySelectorAll(`:is([name="${CSS.escape(plain)}"], [data-field="${CSS.escape(plain)}"] input):not([type=radio], [type=checkbox])`)]
            .filter(box => box.type !== "hidden" && !box.disabled);
        if (at && boxes[at]) {
            return [boxes[at]];
        }
        const shown = boxes.filter(box => !box.hidden);
        const empty = shown.filter(box => box.value.trim() === "");
        return shown.length < 2 ? boxes.slice(0, 1) : empty.length > 0 ? empty : shown;
    }

    /** Its boxes marked wrong; not those a script made that are no part of the form (when-pick.js). */
    const refusedOf = form => [...form.elements].filter(box => box.getAttribute("aria-invalid") === "true");

    function place(form, fields) {
        refusedOf(form).forEach(clear);
        const found = Object.entries(fields ?? {}).map(([name, reason]) => [boxesOf(form, name), reason]);
        if (found.length === 0 || found.some(([boxes]) => boxes.length === 0)) {
            return false;
        }
        for (const [[first, ...others], reason] of found) {
            show(first, reason);
            for (const box of others) {
                box.setAttribute("aria-describedby", errorId(first));
                look(box, true);
            }
        }
        // As they stand in the form, whatever order the reasons came in.
        const first = refusedOf(form)[0];
        reveal(document.getElementById(errorId(first)) ?? first, first);
        return true;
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

    /** What the form says first, and its box: an error of the form as a whole, or of one of its boxes; null when there is none. */
    function firstOf(form) {
        const whole = form.querySelector(":scope > [role=alert]");
        const error = whole ?? form.querySelector("[id$='-error']");
        return error && [error, whole ? null : form.querySelector(`[aria-describedby~="${error.id}"]`)];
    }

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
        for (const error of errors) {
            // The box the error stands under is the same on both pages.
            const sent = error.parentElement.querySelector(":scope > input[id], :scope > select[id], :scope > textarea[id]")
                ?? answer.querySelector(`[id][aria-describedby~="${error.id}"]`);
            const input = sent && document.getElementById(sent.id);
            if (input) {
                error.setAttribute("role", "alert");
                field(input).append(error);
            }
        }
        if (whole) {
            form.prepend(whole);
        }
        const first = firstOf(form);
        if (!first) {
            return false;
        }
        reveal(...first);
        return true;
    }

    window.javaboardFormErrors = { take, place, show, clear, reveal, visibleCount };

    const refused = document.querySelector(".comment-form textarea[aria-invalid=true]");
    if (refused) {
        // After the browser has gone to the address's #…, which would move the page and the cursor again.
        window.addEventListener("load", () => reveal(document.getElementById(errorId(refused)), refused));
    }
    const post = document.querySelector("form[data-keep-post]");
    const first = post && firstOf(post);
    if (first) {
        reveal(...first);
    }
})();
