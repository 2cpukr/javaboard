"use strict";

// 내 정보 (templates/my/info.html): pressing a row puts its form in its place, one at a time (<details>, which works without this
// script). The cursor goes into the form, or into the box the server refused. 취소 puts back what is stored and closes
// the row where it is; the form of a row the server opened holds what was typed, so there 취소 loads the page again.
for (const row of document.querySelectorAll(".my-row")) {
    const enter = () => {
        const box = row.querySelector("[data-editor-fields]:not([hidden]) .rich-input")
            ?? row.querySelector("[aria-invalid=true]")
            ?? row.querySelector("form input:not([type=hidden], [type=radio], [hidden]), form textarea, form button:not([hidden])");
        box?.focus();
        if (box?.matches("input:not([type=checkbox], [type=file])")) {
            box.select();
        }
    };
    const sent = row.open;
    if (sent) {
        enter();
    }
    row.addEventListener("toggle", () => {
        if (row.open && !row.querySelector(".my-row-form").contains(document.activeElement)) {
            enter();
        }
    });
    row.querySelector(".my-row-close").addEventListener("click", event => {
        if (sent) {
            return;
        }
        event.preventDefault();
        row.querySelectorAll("form").forEach(form => form.reset());
        row.querySelectorAll("[aria-invalid=true]").forEach(box => window.javaboardFormErrors.clear(box));
        row.querySelectorAll("textarea").forEach(box => box.dispatchEvent(new Event("input")));
        row.open = false;
        row.querySelector("summary").focus();
    });
}

// 자기소개, as plain text or in the web editor. 취소 (the form's reset) puts the stored document back too.
const bio = document.querySelector("#bio-text");
if (bio) {
    const form = bio.closest("form");
    const editorPart = bio.querySelector("[data-editor-fields]");
    const stored = form.elements.bioFormat.value === "RICH" ? editorPart.dataset.stored : null;
    const text = window.javaboardTextOrEditor(bio, form.elements.bioFormat);
    bio.querySelector(".rich-input").setAttribute("aria-label", "자기소개");
    form.addEventListener("reset", () => queueMicrotask(() => {
        text.fill(text.plain.defaultValue, stored);
        text.rich.dispatchEvent(new Event("input"));
    }));
}

// Back from the SNS, from the confirmation or with a reason: the box is not at the top, so it is brought into view.
if (new URLSearchParams(location.search).get("edit") === "social") {
    document.querySelector("#my-social")?.scrollIntoView({block: "center"});
}
