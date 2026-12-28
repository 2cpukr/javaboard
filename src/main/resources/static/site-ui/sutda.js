"use strict";

// 섯다 (templates/games/sutda.html): a button pressed twice sends its form once. A second 가기 would find the round over and
// show that instead of how it ended.
let sent = false;
for (const form of document.querySelectorAll(".sutda-after form")) {
    form.addEventListener("submit", event => {
        if (sent) {
            event.preventDefault();
        }
        sent = true;
    });
}
// The page kept by the browser and shown again by its back button.
window.addEventListener("pageshow", () => {
    sent = false;
});
