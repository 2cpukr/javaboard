"use strict";

// Enter in the post form's boxes goes on to the next one, from the title to the text, instead of sending the post
// (board/write.html); phones show "다음" on that key. A post is sent with its button only. Listens for the key press by
// which a browser would send the form: none comes while a Korean letter is still being put together.
(() => {
    const form = document.querySelector("form[data-keep-post]");
    if (!form) {
        return;
    }
    // The tools of the web editor (site-ui/editor.js) look after their own boxes.
    const own = box => box.closest(".rich-tools") === null;

    form.querySelectorAll("input").forEach(box => {
        if (own(box)) {
            box.enterKeyHint = "next";
        }
    });
    form.addEventListener("keypress", event => {
        if (event.key !== "Enter" || !event.target.matches("input:not([type=file]), select") || !own(event.target)) {
            return;
        }
        event.preventDefault();
        const boxes = [...form.querySelectorAll("input:not([type=file]), select, textarea, .rich-input, button[type=submit]")]
            .filter(box => box === event.target || own(box) && !box.disabled && box.getClientRects().length > 0);
        boxes[boxes.indexOf(event.target) + 1]?.focus();
    });
})();
