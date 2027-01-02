"use strict";

// The permission overview (admin/acl-overview.html): each row's 권한 button opens the shared permission table, and
// "따로 정한 게시판만" leaves only the rows with permissions of their own and the groups they are in. It is kept in the
// address (#own), so it stays when the list is loaded again after the table was saved.
(() => {
    window.adminAcl.attach(".edit-acl");

    const only = document.querySelector("#acl-own-only");
    if (!only) {
        return;
    }
    const rows = [...document.querySelectorAll(".acl-row")];
    const own = rows.filter(row => row.dataset.own === "true");
    const groups = new Set(own.map(row => row.dataset.parentKey));

    function show() {
        for (const row of rows) {
            row.hidden = only.checked && !own.includes(row) && !(!row.dataset.parentKey && groups.has(row.dataset.key));
        }
    }

    only.checked = location.hash === "#own";
    only.addEventListener("change", () => {
        history.replaceState(history.state, "", only.checked ? "#own" : location.pathname + location.search);
        show();
    });
    show();
})();
