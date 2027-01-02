"use strict";

// Sets a small box of that look (.ask-box, .note-box) under the pressed button, or above it when it would run past the bottom of the
// window, its point at the button; no further left than "from", and above it first when "over" is set. The titles' explanations use it too (setting-rows.js).
window.placeAskBox = (box, anchor, { from = 8, over = false } = {}) => {
    const GAP = 8;
    const EDGE = 8;
    const at = anchor.getBoundingClientRect();
    const width = document.documentElement.getBoundingClientRect().right; // Without the room kept for a scrollbar.
    const middle = at.left + at.width / 2;
    const left = Math.max(EDGE, Math.min(Math.max(from, middle - box.offsetWidth / 2), width - box.offsetWidth - EDGE));
    const above = (over || at.bottom + GAP + box.offsetHeight > window.innerHeight) && at.top - GAP - box.offsetHeight >= 0;
    box.classList.toggle("is-above", above);
    box.style.setProperty("--ask-top", `${above ? at.top - GAP - box.offsetHeight : at.bottom + GAP}px`);
    box.style.setProperty("--ask-left", `${left}px`);
    box.style.setProperty("--ask-point", `${Math.max(14, Math.min(middle - left, box.offsetWidth - 14))}px`);
};

// window.askBox(anchor, message): asks a yes/no question in a small box by the pressed button (anchor) instead of the
// browser's own window at the top, on the site and the admin pages. Resolves to true for 확인 and to false for 취소,
// Escape and a press elsewhere. Forms marked data-confirm use it (common.js); it looks like the editor's address box
// (src/main/tailwind/ask-box.css).
// askBox(anchor, message, { note, answers }) asks with a plain line under the question and buttons of its own, each
// { label, answer }: the first is also what Escape and a press elsewhere answer, the last is the main one.
// With { fields } (a form) it also asks for those values, between the question and the buttons: a true answer waits until
// the form is filled in, and its values are read from it afterwards.
window.askBox = (anchor, message, { note = "", fields = null, answers = [{ label: "취소", answer: false }, { label: "확인", answer: true }] } = {}) =>
    new Promise(resolve => {
    // A modal dialog, so it also shows over an open admin dialog and nothing else can be pressed meanwhile.
    const box = document.createElement("dialog");
    box.className = "ask-box";
    box.setAttribute("role", fields ? "dialog" : "alertdialog");
    box.setAttribute("aria-labelledby", "ask-box-text");
    const text = document.createElement("p");
    text.id = "ask-box-text";
    text.className = "ask-box-text";
    text.textContent = message;
    const more = document.createElement("p");
    more.id = "ask-box-note";
    more.className = "ask-box-text";
    more.textContent = note;
    if (note) {
        box.classList.add("has-note");
        box.setAttribute("aria-describedby", more.id);
    }
    if (fields) {
        box.classList.add("has-fields");
        fields.addEventListener("submit", event => {
            event.preventDefault();
            buttons.at(-1).click();
        });
    }
    const row = document.createElement("div");
    row.className = "ask-box-buttons";
    const buttons = answers.map(({ label, answer }, index) => {
        const element = document.createElement("button");
        element.type = "button";
        element.className = "ask-box-button";
        element.classList.toggle("ask-box-no", index === 0);
        element.classList.toggle("ask-box-yes", index === answers.length - 1);
        element.textContent = label;
        element.addEventListener("click", () => {
            if (!answer || !fields || fields.reportValidity()) {
                finish(answer);
            }
        });
        row.append(element);
        return element;
    });
    const dismissed = answers[0].answer;
    box.append(text, ...(note ? [more] : []), ...(fields ? [fields] : []), row);

    function finish(answer) {
        leave();
        // Closing gives the focus back to where it was.
        box.close();
        box.remove();
        resolve(answer);
    }
    box.addEventListener("keydown", event => {
        if (event.repeat && !event.key.startsWith("Arrow")) {
            // A key still held down from pressing the button itself is not an answer.
            event.preventDefault();
        } else if (event.key === "Escape") {
            event.preventDefault();
            finish(dismissed);
        } else if (event.key === "Tab") {
            event.preventDefault();
            const stops = [...box.querySelectorAll("select, input:checked, button")];
            const next = stops.indexOf(document.activeElement) + (event.shiftKey ? -1 : 1);
            stops.at(next % stops.length).focus();
        }
    });
    // A phone's back button.
    box.addEventListener("cancel", event => {
        event.preventDefault();
        finish(dismissed);
    });
    box.addEventListener("click", event => {
        if (window.askBox.pressedOutside(box, event)) {
            finish(dismissed);
        }
    });

    document.body.append(box);
    box.showModal();
    const leave = window.askBox.beside(box, anchor, Boolean(fields));
    (fields?.querySelector("select, input") ?? buttons.at(-1)).focus({preventScroll: true});
});

// Keeps an open box (.ask-box) by the button (placeAskBox) while the page moves or the box grows. With room, the page scrolls for a tall one, which would cover what it asks about when above.
// Returns what stops that once the box is closed.
window.askBox.beside = (box, anchor, room) => {
    const GAP = 8;
    const EDGE = 8;
    const place = () => window.placeAskBox(box, anchor);
    // The button may be partly out of the window (reached with the keyboard).
    anchor.scrollIntoView({block: "nearest"});
    if (room) {
        const at = anchor.getBoundingClientRect();
        const missing = at.bottom + GAP + box.offsetHeight + EDGE - window.innerHeight;
        window.scrollBy({top: Math.max(0, Math.min(missing, at.top - EDGE)), behavior: "instant"});
    }
    place();
    const size = new ResizeObserver(place); // An error or a late answer makes the box taller.
    size.observe(box);
    window.addEventListener("resize", place);
    window.addEventListener("scroll", place, true);
    return () => {
        size.disconnect();
        window.removeEventListener("resize", place);
        window.removeEventListener("scroll", place, true);
    };
};

// A press outside an open box lands on its backdrop, which is the dialog itself.
window.askBox.pressedOutside = (box, event) => {
    const area = box.getBoundingClientRect();
    return event.target === box && (event.clientX < area.left || event.clientX > area.right
        || event.clientY < area.top || event.clientY > area.bottom);
};
