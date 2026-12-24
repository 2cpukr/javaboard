"use strict";

// Tells at once when the second password box differs from the first (sign-up, a new password): on leaving either box,
// not while typing. A toast says it and the message stays at the second box until the two are the same. The boxes are
// found by their ids, <name> and <name>Confirm (fragments/form :: field); the server checks again when the form is
// sent. Loaded after form-errors.js.
(() => {
    const MESSAGE = "비밀번호가 서로 다릅니다.";
    // The toast waits until the page has moved to the next box (a phone scrolls it above the keyboard).
    const TOAST_AFTER_MS = 300;

    function attach(field, again) {
        let error = null;
        let timer = 0;
        const differs = () => again.value !== "" && again.value !== field.value;

        function clear() {
            clearTimeout(timer);
            window.javaboardFormErrors.clear(again);
            error = null;
        }

        for (const box of [field, again]) {
            box.addEventListener("blur", event => {
                // Still in the box: another window came to the front, or the eye button was pressed.
                const next = event.relatedTarget;
                if (!differs() || document.activeElement === box || next?.getAttribute("aria-controls") === box.id) {
                    return;
                }
                clear();
                error = window.javaboardFormErrors.show(again, MESSAGE);
                error.classList.add("form-field-side");
                if (next !== field && next !== again) {
                    // The toast is read out, so the message is not read a second time.
                    error.removeAttribute("role");
                    timer = setTimeout(() => window.javaboardToast(MESSAGE, error), TOAST_AFTER_MS);
                }
            });
            box.addEventListener("input", () => {
                if (error ? !differs() : again.value !== "" && again.value === field.value) {
                    clear();
                }
            });
        }
    }

    for (const again of document.querySelectorAll("input[type=password][id$=Confirm]")) {
        const field = document.getElementById(again.id.replace(/Confirm$/, ""));
        if (field) {
            attach(field, again);
        }
    }
})();
