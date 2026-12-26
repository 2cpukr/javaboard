"use strict";

// A one-line box to pick a ready phrase for or to write one's own in (an input with its <datalist>). The browser's own
// list only shows the phrases that match what is in the box, so once one is picked the others are gone. Here the box,
// and the arrow at its end, open the whole list every time; the one in the box is marked. Typing closes the list, and
// the arrow keys, Enter and Esc work as in a select. Without scripts the browser's own list stays.
(() => {
    function begin(box) {
        const phrases = [...box.list.options].map(option => option.value);
        if (phrases.length === 0) {
            return;
        }
        const list = Object.assign(document.createElement("ul"), { className: "pick-list", id: `${box.id}-list`, hidden: true });
        list.setAttribute("role", "listbox");
        list.setAttribute("aria-label", "보기");
        const options = phrases.map((phrase, at) => {
            const option = Object.assign(document.createElement("li"), { id: `${list.id}-${at}`, textContent: phrase });
            option.setAttribute("role", "option");
            return option;
        });
        list.append(...options);
        const arrow = Object.assign(document.createElement("button"), { type: "button", className: "pick-arrow", tabIndex: -1 });
        arrow.setAttribute("aria-label", "보기 펼치기");
        const frame = Object.assign(document.createElement("div"), { className: "pick-box" });
        box.removeAttribute("list");
        box.before(frame);
        frame.append(box, arrow, list);
        box.setAttribute("role", "combobox");
        box.setAttribute("aria-controls", list.id);
        box.setAttribute("aria-autocomplete", "none");

        let at = -1;

        function mark(next) {
            at = next;
            options.forEach((option, index) => option.classList.toggle("is-at", index === at));
            if (at < 0) {
                box.removeAttribute("aria-activedescendant");
            } else {
                box.setAttribute("aria-activedescendant", options[at].id);
                options[at].scrollIntoView({ block: "nearest" });
            }
        }

        function show(open) {
            list.hidden = !open;
            box.setAttribute("aria-expanded", String(open));
            options.forEach(option => option.setAttribute("aria-selected", String(option.textContent === box.value)));
            mark(open ? phrases.indexOf(box.value) : -1);
        }

        function pick(option) {
            box.value = option.textContent;
            box.dispatchEvent(new Event("input", { bubbles: true }));
            box.dispatchEvent(new Event("change", { bubbles: true }));
            show(false);
        }

        box.addEventListener("click", () => show(true));
        box.addEventListener("input", () => show(false));
        box.addEventListener("keydown", event => {
            if (event.isComposing) {
                return;
            }
            if (event.key === "ArrowDown" || event.key === "ArrowUp") {
                event.preventDefault();
                if (list.hidden) {
                    show(true);
                } else {
                    const step = event.key === "ArrowDown" ? 1 : -1;
                    mark(at < 0 && step < 0 ? options.length - 1 : (at + step + options.length) % options.length);
                }
            } else if (event.key === "Enter" && at >= 0) {
                event.preventDefault(); // Picks; the next Enter sends the form.
                pick(options[at]);
            } else if (event.key === "Escape" && !list.hidden) {
                event.preventDefault();
                show(false);
            }
        });
        // The cursor stays where it is, so a phone opens no keyboard for the arrow and a pick is not taken for leaving the box.
        frame.addEventListener("mousedown", event => {
            if (event.target !== box) {
                event.preventDefault();
            }
        });
        arrow.addEventListener("click", () => show(list.hidden));
        list.addEventListener("click", event => {
            const option = event.target.closest("[role=option]");
            if (option) {
                pick(option);
            }
        });
        box.addEventListener("blur", () => show(false));
        document.addEventListener("click", event => {
            if (!list.hidden && !frame.contains(event.target)) {
                show(false);
            }
        });
        show(false);
    }

    document.querySelectorAll("input[list]").forEach(begin);
})();
