"use strict";

// One notice slot in the header for every admin page.
// adminNotice.show(message) displays it now; adminNotice.reloadWith(message, row) shows it after a reload, and
// adminNotice.goWith(url, message, row) on the page it goes to. With row (the data-id of a table's row there) the page
// opens at that row, marked for a moment; adminNotice.row is that id then, else null.
(() => {
    const storageKey = "admin-notice";
    const rowKey = "admin-notice-row";
    const hideAfterMs = 8000;
    const stuckAfterMs = 10000;
    const box = document.querySelector("#admin-notice");
    const text = document.querySelector("#admin-notice-text");
    const close = document.querySelector("#admin-notice-close");
    let timer = null;

    function hide() {
        clearTimeout(timer);
        box.hidden = true;
    }

    function show(message) {
        clearTimeout(timer);
        text.textContent = message;
        box.title = message;
        box.hidden = false;
        timer = setTimeout(hide, hideAfterMs);
    }

    function leave(message, row) {
        if (message) {
            sessionStorage.setItem(storageKey, message);
        }
        if (row) {
            sessionStorage.setItem(rowKey, row);
        }
    }

    function take(key) {
        const left = sessionStorage.getItem(key);
        sessionStorage.removeItem(key);
        return left;
    }

    function reloadWith(message, row) {
        leave(message, row);
        window.location.reload();
        // Until the new page is here, the rows' buttons would open what was there before. It may never come: the
        // administrator may choose to stay, or the network may be gone.
        document.body.inert = true;
        setTimeout(() => { document.body.inert = false; }, stuckAfterMs);
    }

    function goWith(url, message, row) {
        leave(message, row);
        window.location.assign(url);
    }

    function goTo(id) {
        const found = document.querySelector(`tr[data-id="${CSS.escape(id)}"]`);
        found?.classList.add("is-arrived");
        found?.scrollIntoView({ block: "nearest" });
    }

    close.addEventListener("click", hide);
    box.addEventListener("mouseenter", () => clearTimeout(timer));
    box.addEventListener("mouseleave", () => { if (!box.hidden) timer = setTimeout(hide, hideAfterMs); });

    const message = take(storageKey);
    const row = take(rowKey);
    if (message) {
        show(message);
    }
    if (row) {
        window.addEventListener("load", () => goTo(row)); // The browser has scrolled a page loaded again to where it was.
    }

    window.adminNotice = { show, hide, reloadWith, goWith, row };
})();
