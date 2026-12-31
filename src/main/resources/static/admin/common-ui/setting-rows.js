"use strict";

// The question marks of the setting rows (admin/setting-rows.html): each opens and closes the explanation of its row. A form
// that is opened again (reset) starts with all of them closed.
document.addEventListener("click", ({ target }) => {
    const ask = target.closest?.(".opt-ask");
    ask?.setAttribute("aria-expanded", String(ask.getAttribute("aria-expanded") !== "true"));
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
