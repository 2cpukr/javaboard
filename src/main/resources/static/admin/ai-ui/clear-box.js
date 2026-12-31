"use strict";

// The boxes of what is tried on the AI screens get a × on their right while something is in them: it empties the box
// and leaves the cursor there, for the next address to be pasted.
for (const box of document.querySelectorAll("#try-form :is(input, textarea)")) {
    const name = box.labels[0].textContent; // Before the box is taken out of the page for a moment.
    const around = document.createElement("div");
    around.className = "clear-box";
    box.replaceWith(around);
    const button = document.createElement("button");
    button.type = "button";
    button.textContent = "×";
    button.title = "모두 지우기";
    button.setAttribute("aria-label", `${name} 모두 지우기`);
    const show = () => { button.hidden = !box.value; };
    button.addEventListener("click", () => {
        box.value = "";
        box.dispatchEvent(new Event("input", { bubbles: true }));
        box.focus();
    });
    box.addEventListener("input", show);
    around.append(box, button);
    show();
}
