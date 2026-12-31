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
    // Drawn, as the other marks of the admin screens are: words there have three sizes only.
    const cross = document.createElementNS("http://www.w3.org/2000/svg", "svg");
    cross.setAttribute("viewBox", "0 0 10 10");
    cross.setAttribute("aria-hidden", "true");
    const lines = document.createElementNS("http://www.w3.org/2000/svg", "path");
    lines.setAttribute("d", "M1 1l8 8M9 1l-8 8");
    cross.append(lines);
    button.append(cross);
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
