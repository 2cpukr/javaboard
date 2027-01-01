"use strict";

// 메일 요청 기록: "도메인 차단" on the row of a mail that did not arrive adds its domain to 이메일 도메인 차단, noting why. The
// dialog first tells how many members use the domain, so that one many use is not blocked by mistake.
(() => {
    const request = window.adminApi.client("../api/admin/email-domain-blocks");
    const members = document.querySelector("#block-members");
    let reason = "";
    let asked = null;

    async function countMembers(domain) {
        asked = domain;
        members.textContent = "세는 중";
        let text = "(세지 못했습니다)";
        try {
            const { count } = await request(`members?domain=${encodeURIComponent(domain)}`);
            text = `${count.toLocaleString("ko-KR")}명`;
        } catch {
            // The number is a help only: the domain can be blocked without it.
        }
        if (asked === domain) {
            members.textContent = text;
        }
    }

    window.adminDialogs.confirmEach({
        buttons: ".block-domain",
        dialog: document.querySelector("#block-dialog"),
        name: document.querySelector("#block-name"),
        nameKey: "name",
        opening: button => {
            reason = button.dataset.reason;
            countMembers(button.dataset.name);
        },
        errors: document.querySelector("#block-errors"),
        confirm: document.querySelector("#block-confirm"),
        action: domain => request("", { method: "POST", json: { domains: domain, reason, expiresOn: null } }),
        doneMessage: domain => `${domain}을 차단했습니다.`
    });
})();
