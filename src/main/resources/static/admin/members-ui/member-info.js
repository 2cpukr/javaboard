"use strict";

// "정보 조회" on the member lists (admin/member-info :: reveal): asks the server for the member's details, which it
// writes to the audit log, and shows them in place of the masked ones until the page is loaded again.
// window.memberInfo.fetch(path) gives { id, username, nickname, email, lastLoginIp } for other scripts (the edit
// dialog); path is relative to the member API ("12/info") or absolute (the buttons' data-info-url).
(() => {
    const request = window.adminApi.client("../api/admin/members");

    function fetchInfo(url) {
        return request(url, { method: "POST" });
    }

    function show(row, info) {
        const fields = { ".nickname": info.nickname ?? "-", ".username": info.username, ".email": info.email ?? "-",
            ".last-login-ip": info.lastLoginIp };
        for (const [selector, value] of Object.entries(fields)) {
            const element = row.querySelector(selector);
            if (element && value) {
                element.textContent = value;
                element.title = value;
            }
        }
        row.classList.add("bg-amber-50");
    }

    for (const button of document.querySelectorAll(".reveal-info")) {
        button.addEventListener("click", async () => {
            if (button.disabled) {
                return;
            }
            button.disabled = true;
            try {
                show(button.closest("tr"), await fetchInfo(button.dataset.infoUrl));
                button.remove();
            } catch (error) {
                button.disabled = false;
                window.alert(error.status ? error.message : window.adminApi.connectionError);
            }
        });
    }

    window.memberInfo = { fetch: fetchInfo };
})();
