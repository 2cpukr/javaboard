"use strict";

// A form with data-send-when-picked is sent as soon as something in it is picked (내 글 모음's style and theme, 마이페이지's
// AI choice). Without this script the form's own button does the same.
for (const form of document.querySelectorAll("form[data-send-when-picked]")) {
    form.addEventListener("change", event => {
        if (!event.target.hasAttribute("data-already")) {
            form.requestSubmit();
        }
    });
}
