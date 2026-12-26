"use strict";

// A form with data-send-when-picked is sent as soon as something in it is picked (내 글 모음's style and theme, 마이페이지's
// AI choice), also one that came into the page later (swap-parts.js). Without this script the form's own button does the same.
document.addEventListener("change", event => {
    const form = event.target.closest("form[data-send-when-picked]");
    if (form && !event.target.hasAttribute("data-already")) {
        form.requestSubmit();
    }
});
