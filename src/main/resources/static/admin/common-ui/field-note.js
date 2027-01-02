"use strict";

// What to know about the value just picked in a field, in a small box right under it (javaboardFieldBox, field-box.js) that lies
// over the page (user decision 2027-01-02); the field keeps an amber frame while there is something to know. Saving is not
// stopped. adminFieldNote(field) gives say(lines, { show }): the lines to tell ([] for none any more), shown at once with
// show. They are shown again when the field is come back to; a press elsewhere, Escape or going on to another
// field closes the box; in a dialog that Escape is also the dialog's (dialogs.js). remove() is for a field that is taken
// off the page.
window.adminFieldNote = field => {
    let text = "";
    let close = null;

    function hide() {
        close?.();
        close = null;
        document.removeEventListener("pointerdown", elsewhere, true);
        document.removeEventListener("focusin", elsewhere);
        document.removeEventListener("keydown", escaped);
    }

    function elsewhere({ target }) {
        if (target !== field) {
            hide();
        }
    }

    function escaped({ key }) {
        if (key === "Escape") {
            hide();
        }
    }

    function show() {
        hide();
        if (text && field.isConnected) {
            close = window.javaboardFieldBox(field, text, { tone: "caution" });
            document.addEventListener("pointerdown", elsewhere, true);
            document.addEventListener("focusin", elsewhere);
            document.addEventListener("keydown", escaped);
        }
    }

    field.addEventListener("focus", show);
    field.closest("dialog")?.addEventListener("close", hide);

    return {
        say(lines, { show: now = false } = {}) {
            const shown = close !== null;
            text = lines.join("\n");
            field.classList.toggle("field-noted", text !== "");
            if (now || shown) {
                show();
            }
        },
        remove: hide
    };
};
