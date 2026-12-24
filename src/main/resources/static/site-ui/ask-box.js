"use strict";

// window.askBox(anchor, message): asks a yes/no question in a small box by the pressed button (anchor) instead of the
// browser's own window at the top, on the site and the admin pages. Resolves to true for 확인 and to false for 취소,
// Escape and a press elsewhere. Forms marked data-confirm use it (common.js); it looks like the editor's address box
// (src/main/tailwind/ask-box.css).
window.askBox = (anchor, message) => new Promise(resolve => {
    const GAP = 8;
    const EDGE = 8;
    // A modal dialog, so it also shows over an open admin dialog and nothing else can be pressed meanwhile.
    const box = document.createElement("dialog");
    box.className = "ask-box";
    box.setAttribute("role", "alertdialog");
    box.setAttribute("aria-labelledby", "ask-box-text");
    const text = document.createElement("p");
    text.id = "ask-box-text";
    text.className = "ask-box-text";
    text.textContent = message;
    const row = document.createElement("div");
    row.className = "ask-box-buttons";
    const button = (label, className, answer) => {
        const element = document.createElement("button");
        element.type = "button";
        element.className = `ask-box-button ${className}`;
        element.textContent = label;
        element.addEventListener("click", () => finish(answer));
        row.append(element);
        return element;
    };
    const no = button("취소", "ask-box-no", false);
    const yes = button("확인", "ask-box-yes", true);
    box.append(text, row);

    // Under the button, or above it when it would run past the bottom of the window, its point at the button.
    const place = () => {
        const at = anchor.getBoundingClientRect();
        const width = document.documentElement.clientWidth;
        const middle = at.left + at.width / 2;
        const left = Math.max(EDGE, Math.min(middle - box.offsetWidth / 2, width - box.offsetWidth - EDGE));
        const above = at.bottom + GAP + box.offsetHeight > window.innerHeight && at.top - GAP - box.offsetHeight >= 0;
        box.classList.toggle("is-above", above);
        box.style.setProperty("--ask-top", `${above ? at.top - GAP - box.offsetHeight : at.bottom + GAP}px`);
        box.style.setProperty("--ask-left", `${left}px`);
        box.style.setProperty("--ask-point", `${Math.max(14, Math.min(middle - left, box.offsetWidth - 14))}px`);
    };
    function finish(answer) {
        window.removeEventListener("resize", place);
        window.removeEventListener("scroll", place, true);
        // Closing gives the focus back to where it was.
        box.close();
        box.remove();
        resolve(answer);
    }
    box.addEventListener("keydown", event => {
        if (event.repeat) {
            // A key still held down from pressing the button itself is not an answer.
            event.preventDefault();
        } else if (event.key === "Escape") {
            event.preventDefault();
            finish(false);
        } else if (event.key === "Tab") {
            event.preventDefault();
            (document.activeElement === yes ? no : yes).focus();
        }
    });
    // A phone's back button.
    box.addEventListener("cancel", event => {
        event.preventDefault();
        finish(false);
    });
    // A press outside the box lands on the dialog's backdrop.
    box.addEventListener("click", event => {
        const area = box.getBoundingClientRect();
        if (event.target === box && (event.clientX < area.left || event.clientX > area.right
                || event.clientY < area.top || event.clientY > area.bottom)) {
            finish(false);
        }
    });

    document.body.append(box);
    // The button may be partly out of the window (reached with the keyboard).
    anchor.scrollIntoView({block: "nearest"});
    box.showModal();
    place();
    yes.focus({preventScroll: true});
    window.addEventListener("resize", place);
    window.addEventListener("scroll", place, true);
});
