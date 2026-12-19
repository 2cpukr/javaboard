"use strict";

// The marketing mailings (admin/marketing.html): canceling one that has not started, deleting one that ended, and
// saving the common footer.
(() => {
    const request = window.adminApi.client(document.querySelector("#content").dataset.api);

    window.adminDialogs.confirmEach({
        buttons: ".cancel-campaign",
        dialog: document.querySelector("#cancel-dialog"),
        name: document.querySelector("#cancel-name"),
        nameKey: "name",
        errors: document.querySelector("#cancel-errors"),
        confirm: document.querySelector("#cancel-confirm"),
        action: id => request(encodeURIComponent(id) + "/cancel", { method: "POST" }),
        doneMessage: name => `'${name}' 발송을 취소했습니다.`
    });

    window.adminDialogs.confirmEach({
        buttons: ".delete-campaign",
        dialog: document.querySelector("#delete-dialog"),
        name: document.querySelector("#delete-name"),
        nameKey: "name",
        errors: document.querySelector("#delete-errors"),
        confirm: document.querySelector("#delete-confirm"),
        action: id => request(encodeURIComponent(id), { method: "DELETE" }),
        doneMessage: name => `'${name}' 발송을 삭제했습니다.`
    });

    const form = document.querySelector("#footer-form");
    const errors = document.querySelector("#footer-errors");
    const save = document.querySelector("#footer-submit");
    form.addEventListener("submit", async event => {
        event.preventDefault();
        save.disabled = true;
        try {
            await request("footer", { method: "PUT", json: { footer: form.elements.footer.value } });
            window.adminNotice.reloadWith("공통 아래 문구를 저장했습니다.");
        } catch (error) {
            window.adminApi.showErrors(errors, error, { footer: "공통 아래 문구" });
            save.disabled = false;
        }
    });
})();
