"use strict";

// Shared by every site page (fragments/head.html) and admin page (admin/layout.html).
// A browser keeps the page one leaves whole and shows it again on Back without asking the server. Once a member signed
// out, a page drawn for them (내 정보, messages, the admin dashboard) must not come back that way. Browsers drop such a
// page when the session cookie goes, but Chrome keeps the one that signing in led straight to. Signing in and out renews
// the CSRF cookie too, and a script may read that: a kept page that finds another one is opened anew, as whoever is here
// now sees it.
(() => {
    const token = () => document.cookie.split("; ").find(cookie => cookie.startsWith("XSRF-TOKEN="));
    const drawnWith = token();
    window.addEventListener("pageshow", event => {
        if (event.persisted && drawnWith && token() !== drawnWith) {
            document.documentElement.hidden = true;
            location.reload();
        }
    });
})();
