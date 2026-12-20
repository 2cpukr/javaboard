"use strict";

// Board pages (forms marked data-confirm ask first: site-ui/common.js).
// Buttons marked data-toggle (a comment's "답글" and "수정", a one-line post's "수정" and "취소") open and close the form with that id.
for (const button of document.querySelectorAll("button[data-toggle]")) {
    const target = document.getElementById(button.dataset.toggle);
    if (!target) {
        continue;
    }
    button.setAttribute("aria-controls", target.id);
    button.setAttribute("aria-expanded", String(!target.hidden));
    button.addEventListener("click", () => {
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

// A link to a comment written before comments came in pages (#comment-12 only): when it is not on this page, open
// the page that holds it (?comment=12).
(() => {
    const match = /^#comment-(\d+)$/.exec(location.hash);
    const comments = document.querySelector("[data-comment-pages]");
    if (!match || !comments || Number(comments.dataset.commentPages) < 2 || document.getElementById(match[0].slice(1))) {
        return;
    }
    const url = new URL(location.href);
    if (!url.searchParams.has("comment")) {
        url.searchParams.set("comment", match[1]);
        url.searchParams.delete("cpage");
        location.replace(url.toString());
    }
})();
