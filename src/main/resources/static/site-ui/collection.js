"use strict";

// 내 글 모음 (my/collection.html): the preview of an imported theme follows the colours picked. Picks are sent at once by
// site-ui/send-when-picked.js.
(() => {
    const preview = document.getElementById("theme-preview");
    document.getElementById("theme-choices")?.addEventListener("change", event => {
        if (event.target.name === "colors") {
            const address = new URL(preview.href);
            address.searchParams.set("palette", event.target.value);
            preview.href = address.href;
        }
    });
})();
