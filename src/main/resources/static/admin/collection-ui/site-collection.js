"use strict";

// One site collection's screen (admin/site-collection.html): what the server says was saved goes to the header's notice, and so does the outcome of
// "주소 복사" (site-ui/copy-text.js, which tells it to javaboardToast on the site's own pages). Loaded before both.
(() => {
    window.javaboardToast = message => window.adminNotice.show(message);
    for (const saved of document.querySelectorAll("[data-notice]")) {
        window.adminNotice.show(saved.textContent);
        saved.hidden = true;
    }
})();
