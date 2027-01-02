"use strict";

// The question marks beside a screen's title and its setting rows (admin/setting-rows.html): each opens its explanation in a
// small box over the page (user decision 2027-01-02), so nothing below it moves. A press elsewhere, Escape or the mark again
// closes it, as the browser does for a popover.
const ASK_PLACES = ".admin-head, .opt-row";
const FIELD = ":is(input:not([type=hidden]), select, textarea)";
function explanationOf(ask) {
    const place = ask.closest(ASK_PLACES);
    const note = place.querySelector(":scope > .admin-head-note, :scope > .opt-more");
    if (note.popover) {
        return note;
    }
    let gone;
    const stay = () => { gone = clearTimeout(gone); };
    const put = () => {
        const { left, top, bottom, width, height } = ask.getBoundingClientRect();
        const there = document.elementFromPoint(left + width / 2, top + height / 2);
        if (ask.contains(there) || note.contains(there)) { // The box itself may lie over the mark until it is placed.
            stay();
            // A box to fill in that stands under the name (on a phone, or several lines) stays in sight.
            const field = place.querySelector(FIELD);
            window.placeAskBox(note, ask, { from: place.getBoundingClientRect().left, over: field?.getBoundingClientRect().top >= bottom });
        } else if (note.matches(":popover-open")) {
            // Scrolled out of sight, or under the header; while the window changes its size it may only look so for a moment.
            gone ??= setTimeout(() => note.hidePopover(), 200);
        }
    };
    note.popover = "auto";
    note.classList.add("note-box");
    ask.popoverTargetElement = note;
    note.addEventListener("beforetoggle", ({ newState }) => {
        const opens = newState === "open";
        ask.setAttribute("aria-expanded", String(opens));
        const listen = opens ? "addEventListener" : "removeEventListener";
        stay();
        window[listen]("resize", put);
        window[listen]("scroll", put, true);
        if (opens) {
            requestAnimationFrame(put); // Once it is shown and has a size, before it is painted.
        }
    });
    // Gone on to another row with Tab: it would cover what is filled in next.
    place.addEventListener("focusout", ({ relatedTarget }) => {
        if (relatedTarget && !place.contains(relatedTarget)) {
            note.hidePopover();
        }
    });
    place.closest("dialog")?.addEventListener("close", () => note.hidePopover()); // Or it would be there at the next opening.
    return note;
}
document.addEventListener("click", ({ target }) => {
    const ask = target.closest?.(".opt-ask");
    if (ask) {
        explanationOf(ask); // From then on the browser opens and closes it, this press included.
        // With a mouse the row's box is ready to be written in while the words are read; on a phone that would open the keyboard.
        if (matchMedia("(pointer: fine)").matches && ask.tabIndex === -1) {
            ask.closest(".opt-row").querySelector("input:read-write, textarea:read-write")?.focus({ preventScroll: true });
        }
    }
});

// In a dialog Escape closes the box only, before dialogs.js would close the dialog. The boxes that come by themselves
// (.field-tip, field-box.js) do not hold Escape back.
document.addEventListener("keydown", event => {
    const note = event.key === "Escape" && !event.isComposing && document.querySelector(".note-box:not(.field-tip):popover-open");
    if (note) {
        event.preventDefault();
        note.hidePopover();
    }
}, true);

// Tab goes from one box to the next (user request 2027-01-01): a row's question mark is passed over, its explanation is read
// with the box (aria-describedby) and F1 in the box opens it. A row without a box to go to keeps its mark in the way of Tab,
// as titles do. Rows put on the page later are handed in by the script that makes them.
let explanations = 0;
window.explainSettingRows = root => {
    for (const row of root.querySelectorAll(".opt-row:has(.opt-ask:not([hidden])):has(.opt-more)")) {
        const box = row.querySelector(`${FIELD}:enabled`);
        if (!box) {
            continue;
        }
        const ask = row.querySelector(".opt-ask");
        const more = row.querySelector(".opt-more");
        const group = "[role=radiogroup], [role=group]";
        const told = row.matches(group) ? row : row.querySelector(group) ?? box;
        more.id ||= `opt-more-${++explanations}`;
        told.setAttribute("aria-describedby", `${told.getAttribute("aria-describedby") ?? ""} ${more.id}`.trim());
        ask.tabIndex = -1;
        ask.title = `${ask.getAttribute("aria-label")} (F1)`;
    }
};
window.explainSettingRows(document);
document.addEventListener("keydown", event => {
    const ask = event.key === "F1" && event.target.closest?.(".opt-row")?.querySelector(".opt-ask:not([hidden])");
    if (ask) {
        event.preventDefault(); // The browser's own help.
        explanationOf(ask).togglePopover();
    }
});

// What only counts while another setting of the screen holds a value (data-only-when: its key, data-only-is: the value; admin/setting-values.html).
function showWhatCounts() {
    for (const part of document.querySelectorAll("[data-only-when]")) {
        const [chosen] = [...document.getElementsByName(part.dataset.onlyWhen)].filter(field => field.type !== "radio" || field.checked);
        part.hidden = Boolean(chosen) && (chosen.type === "checkbox" ? String(chosen.checked) : chosen.value) !== part.dataset.onlyIs;
    }
}
document.addEventListener("change", showWhatCounts);
window.addEventListener("pageshow", showWhatCounts);
document.addEventListener("reset", () => setTimeout(showWhatCounts)); // Once the boxes hold what they did.
