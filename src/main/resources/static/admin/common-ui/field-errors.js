"use strict";

// Which box was filled in wrongly (user decision 2027-01-02): every refused box of a form has a red border (.admin-invalid), and
// the one the cursor is in says why in a small box right under it (site-ui/field-box.js), over the page, so nothing moves.
// Nothing of it is told beside the save button. Every admin form gets this through adminApi.showErrors.
// adminFieldErrors.show(scope, reasons) marks the boxes of a form (or dialog) by the names the server knows them by, goes to
// the first and returns the names it found no box for, which are to be told elsewhere. reasons: why, by name.
// - A box the server knows by another name says so in data-sends; so does whatever stands for a value that has no box (an editor).
// - Choices are marked as the whole row of them, a hidden box as what stands for it.
// - A box in a tab or part that is not shown gets the event "field-wanted", which bubbles: whoever hides it shows it.
// What the browser itself finds (an empty required box, a number out of range) is shown the same way, every box at once.
// adminFieldErrors.clear(box) takes the mark off one, or off all within a form. A box that is changed loses its own, and a form
// that is sent again loses all.
window.adminFieldErrors = (() => {
    const CHOICES = ".opt-choice, .opt-boxes, .opt-marks, [role=radiogroup], fieldset";
    /** Why, by what is marked. */
    const reasonOf = new Map();
    let told = null; // What the small box is about.
    let close = null;

    const baseOf = name => name.replace(/\[\d+]$/, "");
    const within = target => [...reasonOf.keys()].find(box => box.contains(target));

    /** What is marked for a name: the box itself, or what stands for it on the screen. */
    function find(scope, name) {
        const named = [...(scope.elements ?? scope.querySelectorAll("input, select, textarea"))].filter(box => box.name === name);
        const boxes = [...named, ...scope.querySelectorAll(`[data-sends="${CSS.escape(name)}"]`)];
        const marks = boxes.filter(one => one.type !== "hidden" && !one.hidden)
            .map(one => ["radio", "checkbox"].includes(one.type) ? one.closest(CHOICES) ?? one : one);
        const rows = boxes.map(one => one.closest("[data-limits], .opt-row")).filter(Boolean);
        return [...marks, ...rows].find(one => one.checkVisibility()) ?? marks[0] ?? rows[0] ?? null;
    }

    function hide() {
        close?.();
        told = close = null;
    }

    function tell(box) {
        hide();
        told = box;
        close = window.javaboardFieldBox(box, reasonOf.get(box));
    }

    function clear(what) {
        for (const box of [...reasonOf.keys()].filter(one => what.contains(one) || one.form === what)) {
            box.classList.remove("admin-invalid");
            box.removeAttribute("aria-invalid");
            reasonOf.delete(box);
            if (box === told) {
                hide();
            }
        }
    }

    function go(box) {
        if (!box.checkVisibility()) {
            box.dispatchEvent(new Event("field-wanted", { bubbles: true }));
            box.closest(".opt-under")?.closest(".opt-part").classList.add("opt-all");
        }
        if (!box.checkVisibility()) {
            return false;
        }
        const input = box.matches("input, select, textarea") ? box
            : box.querySelector("input:checked, input:not([type=hidden]), select, textarea:not([hidden]), [contenteditable=true]");
        input?.focus({ preventScroll: true });
        box.scrollIntoView({ block: "center" });
        tell(box);
        return true;
    }

    /** Marks the boxes with their reasons and goes to the first; false when none of them can be shown. */
    function mark(found) {
        const boxes = [...found.keys()].sort((a, b) => a.compareDocumentPosition(b) & Node.DOCUMENT_POSITION_FOLLOWING ? -1 : 1);
        for (const box of boxes) {
            reasonOf.set(box, [...new Set(found.get(box))].join("\n"));
            box.classList.add("admin-invalid");
            box.setAttribute("aria-invalid", "true");
        }
        return boxes.some(go);
    }

    function show(scope, reasons) {
        clear(scope);
        const unplaced = [];
        const found = new Map();
        for (const [name, texts] of Object.entries(reasons)) {
            const box = find(scope, baseOf(name));
            if (box) {
                found.set(box, [...found.get(box) ?? [], ...[texts].flat()]);
            } else {
                unplaced.push(name);
            }
        }
        // What cannot be shown belongs to a choice that was not made: it is told in words.
        if (found.size && !mark(found)) {
            clear(scope);
            return Object.keys(reasons);
        }
        return unplaced;
    }

    function changed({ target }) {
        const box = within(target);
        if (box) {
            clear(box);
        }
    }

    /** The boxes the browser found, until it is through with the form. */
    let invalid = null;
    document.addEventListener("invalid", event => {
        event.preventDefault(); // Its own bubble, which tells of one box only.
        if (!invalid) {
            invalid = new Map();
            clear(event.target.form ?? event.target);
            setTimeout(() => {
                const found = invalid;
                invalid = null;
                mark(found);
            });
        }
        invalid.set(event.target, [event.target.validationMessage]);
    }, true);

    document.addEventListener("input", changed);
    document.addEventListener("change", changed);
    document.addEventListener("focusin", ({ target }) => {
        const box = within(target);
        if (box && box !== told) {
            tell(box);
        } else if (!box) {
            hide(); // It would cover what is filled in next.
        }
    });
    document.addEventListener("submit", ({ target }) => clear(target), true);
    document.addEventListener("reset", ({ target }) => clear(target), true);
    document.addEventListener("close", ({ target }) => clear(target), true);

    return { show, clear };
})();

// A form that the server sent back: why, in an element that names its box (data-refused-box), goes to that box.
window.addEventListener("load", () => {
    for (const why of document.querySelectorAll("[data-refused-box]")) {
        const reasons = {[why.dataset.refusedBox]: [why.textContent]};
        why.hidden = window.adminFieldErrors.show(why.closest("section, form"), reasons).length === 0;
    }
});
