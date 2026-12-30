"use strict";

// The question marks of the setting rows (admin/setting-rows.html): each opens and closes the explanation of its row. A form
// that is opened again (reset) starts with all of them closed.
document.addEventListener("click", ({ target }) => {
    const ask = target.closest?.(".opt-ask");
    ask?.setAttribute("aria-expanded", String(ask.getAttribute("aria-expanded") !== "true"));
});
document.addEventListener("reset", ({ target }) => {
    for (const ask of target.querySelectorAll(".opt-ask")) {
        ask.setAttribute("aria-expanded", "false");
    }
});
