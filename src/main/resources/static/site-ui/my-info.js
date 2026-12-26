"use strict";

// 내 정보 (templates/my/info.html): pressing a row puts its form in its place, one at a time (<details>, which works without this
// script). The cursor goes into the form, or into the box the server refused. 취소 puts back what is stored and closes
// the row where it is; the form of a row the server opened holds what was typed, so there 취소 loads the page again.
for (const row of document.querySelectorAll(".my-row")) {
    const enter = () => {
        const box = row.querySelector("[aria-invalid=true]")
            ?? row.querySelector("form input:not([type=hidden], [hidden]), form textarea, form button:not([hidden])");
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

// A picture larger than the server takes is said before it is sent, next to its box.
for (const box of document.querySelectorAll(".my-row input[type=file][data-max-bytes]")) {
    const most = Number(box.dataset.maxBytes);
    box.addEventListener("change", () => box.setCustomValidity(box.files[0]?.size > most
        ? `그림 파일은 ${Math.floor(most / 1024 / 1024)}MB까지 올릴 수 있습니다.` : ""));
}
