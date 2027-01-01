"use strict";

// Tells the server that a link with something told of it (data-link: which one; dto/board/LinkBox, fragments/today-links) was
// opened, once a day per browser (today.js). The link itself stays the page's own address and opens as any other; nothing waits
// for the report.
(() => {
    const address = document.currentScript.dataset.tell;

    function opened(event) {
        // auxclick: the wheel opens it in a new tab, the right button opens a menu.
        if (event.type === "auxclick" && event.button !== 1) {
            return;
        }
        const id = event.target.closest?.("a[data-link]")?.dataset.link;
        if (id && window.javaboardToday.first(`javaboard.slot.link.${id}`)) {
            window.javaboardToday.tell(`${address}?i=${id}`);
        }
    }

    document.addEventListener("click", opened);
    document.addEventListener("auxclick", opened);
})();
