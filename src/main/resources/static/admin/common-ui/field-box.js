"use strict";

// A small box right under a box of a form, its point at it, over the page so that nothing moves (.note-box.field-tip,
// src/main/tailwind/ask-box.css). adminFieldBox(anchor, text, { tone }) shows one and returns what closes it. tone: "error"
// (why it was refused: field-errors.js) or "caution" (what it would do). Lines are parted by line breaks. It goes with its
// anchor when the page scrolls, and above it where it would cover a button that saves. It takes no presses.
window.adminFieldBox = (anchor, text, { tone = "error" } = {}) => {
    const note = document.createElement("div");
    note.className = `note-box field-tip is-${tone}`;
    note.popover = "manual";
    note.setAttribute("role", tone === "error" ? "alert" : "status");
    note.textContent = text;

    function covers() {
        const own = note.getBoundingClientRect();
        return [...document.querySelectorAll("[type=submit]")].some(button => {
            const one = button.getBoundingClientRect();
            return one.width && own.left < one.right && one.left < own.right && own.top < one.bottom && one.top < own.bottom;
        });
    }

    function place() {
        const at = anchor.getBoundingClientRect();
        // Scrolled out of sight, or under the header or the bar with the save button.
        const there = document.elementFromPoint(at.left + at.width / 2, at.top + at.height / 2);
        note.classList.toggle("is-away", !anchor.contains(there) && !there?.contains(anchor));
        window.placeAskBox(note, anchor, { from: at.left });
        if (covers()) {
            window.placeAskBox(note, anchor, { from: at.left, over: true });
        }
    }

    (anchor.closest("dialog") ?? document.body).append(note); // Outside an open dialog it would not be read out.
    note.showPopover();
    place();
    window.addEventListener("scroll", place, true);
    window.addEventListener("resize", place);
    return () => {
        window.removeEventListener("scroll", place, true);
        window.removeEventListener("resize", place);
        note.remove();
    };
};
