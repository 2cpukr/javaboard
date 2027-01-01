"use strict";

// The question marks of the setting rows (admin/setting-rows.html): each opens and closes the explanation of its row. A form
// that is opened again (reset) starts with all of them closed.
function toggleExplanation(ask) {
    ask.setAttribute("aria-expanded", String(ask.getAttribute("aria-expanded") !== "true"));
}
document.addEventListener("click", ({ target }) => {
    const ask = target.closest?.(".opt-ask");
    if (ask) {
        toggleExplanation(ask);
    }
});

// Tab goes from one box to the next (user request 2027-01-01): a row's question mark is passed over, its explanation is read
// with the box (aria-describedby) and F1 in the box opens it. A row without a box to go to keeps its mark in the way of Tab,
// as titles do. Rows put on the page later are handed in by the script that makes them.
let explanations = 0;
window.explainSettingRows = root => {
    for (const row of root.querySelectorAll(".opt-row:has(.opt-ask:not([hidden])):has(.opt-more)")) {
        const box = row.querySelector(":is(input:not([type=hidden]), select, textarea):enabled");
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
        toggleExplanation(ask);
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
document.addEventListener("reset", ({ target }) => {
    setTimeout(showWhatCounts); // Once the boxes hold what they did.
    for (const ask of target.querySelectorAll(".opt-ask")) {
        ask.setAttribute("aria-expanded", "false");
    }
});
