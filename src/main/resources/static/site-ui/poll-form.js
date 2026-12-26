"use strict";

// The poll form (board/poll.html): only the first option boxes show, and "항목 더하기" shows one more at a time up to all of
// them. window.javaboardPollForm(root) begins with the form in root once it is put on the page (form-window.js).
window.javaboardPollForm = root => {
    const add = root.querySelector(".poll-option-add");
    if (!add) {
        return; // Only the end can change.
    }
    const FIRST = 3;
    const boxes = [...root.querySelectorAll(".poll-option-input")];
    const filled = () => boxes.findLastIndex(box => box.value !== "") + 1;
    let shown = 0;

    function show(number) {
        shown = Math.max(shown, Math.min(number, boxes.length));
        boxes.forEach((box, at) => { box.hidden = at >= shown; });
        add.hidden = shown === boxes.length;
    }

    show(Math.max(FIRST, filled()));
    add.addEventListener("click", () => {
        show(shown + 1);
        boxes[shown - 1].focus();
    });
    // What was typed is put back (stored-forms.js).
    root.addEventListener("input", () => show(filled()));
};
window.javaboardPollForm(document);
