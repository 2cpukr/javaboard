"use strict";

// 내 글 모음 and the site collection's 꾸미기 (my/collection.html, collection/look.html). Picks are sent at once by
// site-ui/send-when-picked.js, without loading the page (swap-parts.js).
(() => {
    // The box of the address opens under the address and closes again; what was typed in it goes.
    const address = document.getElementById("address");
    const opener = document.getElementById("address-open");
    const show = open => {
        address.hidden = !open;
        opener.setAttribute("aria-expanded", String(open));
        const box = address.querySelector("#address-input");
        if (open) {
            box?.focus();
            box?.select();
        } else {
            box?.form.reset();
            opener.focus();
        }
    };
    opener?.addEventListener("click", event => {
        event.preventDefault();
        show(address.hidden);
    });
    address?.querySelector("#address-close")?.addEventListener("click", event => {
        // One the server refused holds what was typed: there the link loads the page as it is stored.
        if (!address.querySelector("[role=alert]")) {
            event.preventDefault();
            show(false);
        }
    });

    // The preview of an imported theme follows the colours picked.
    document.addEventListener("change", event => {
        const preview = document.getElementById("theme-preview");
        if (preview && event.target.name === "colors") {
            const page = new URL(preview.href);
            page.searchParams.set("palette", event.target.value);
            preview.href = page.href;
        }
    });
})();
