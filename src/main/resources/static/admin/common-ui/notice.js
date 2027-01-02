"use strict";

// Every admin page's short notes, in the same box as on the site (site-ui/toast.js, loaded before this).
// adminNotice.show(message, near) displays one now (at near, the button pressed, when it is given),
// adminNotice.failed(error) why a request came to nothing;
// adminNotice.reloadWith(message, row) shows it after a reload, which keeps what
// was typed in the page's other forms (site-ui/stored-forms.js; without a message the page only loads again), and
// adminNotice.goWith(url, message, row) on the page it goes to. With row (the data-id of a table's row, or of a card, there) the page
// opens at that row, marked for a moment; adminNotice.row is that id then, else null.
(() => {
    const storageKey = "admin-notice";
    const rowKey = "admin-notice-row";
    const show = (message, near) => window.javaboardToast(message, near);
    const failed = error => show(error.status ? error.message : window.adminApi.connectionError);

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
        window.javaboardStoredForms.reload();
    }

    function goWith(url, message, row) {
        leave(message, row);
        window.location.assign(url);
    }

    function goTo(id) {
        const found = document.querySelector(`:is(tr, section)[data-id="${CSS.escape(id)}"]`);
        found?.classList.add("is-arrived");
        if (found) {
            // The browser puts a page loaded again back to where it was by "load", and once more right after it.
            window.history.scrollRestoration = "manual";
            found.scrollIntoView({ block: "nearest" });
            setTimeout(() => { window.history.scrollRestoration = "auto"; }, 500);
        }
    }

    const message = take(storageKey);
    const row = take(rowKey);
    if (message) {
        show(message);
    }
    if (row) {
        window.addEventListener("load", () => goTo(row)); // The browser has scrolled a page loaded again to where it was.
    }

    window.adminNotice = { show, failed, reloadWith, goWith, row };
})();
