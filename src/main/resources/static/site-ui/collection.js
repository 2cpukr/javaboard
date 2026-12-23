"use strict";

// 내 글 모음 (my/collection.html): a picked style, theme or picture is sent at once, and the preview of an imported theme
// follows the colours picked. Without this script the page's own buttons do the same.
(() => {
    for (const form of document.querySelectorAll("form[data-send-when-picked]")) {
        form.addEventListener("change", event => {
            if (!event.target.hasAttribute("data-already")) {
                form.requestSubmit();
            }
        });
    }

    const preview = document.getElementById("theme-preview");
    document.getElementById("theme-choices")?.addEventListener("change", event => {
        if (event.target.name === "colors") {
            const address = new URL(preview.href);
            address.searchParams.set("palette", event.target.value);
            preview.href = address.href;
        }
    });
})();
