"use strict";

// The mailings listed on admin/marketing.html (canceling one that has not started, stopping one being sent) and on
// admin/marketing-stats.html (taking back what one sent, which the queue removes, and deleting one that ended).
(() => {
    const request = window.adminApi.client(document.querySelector("#content").dataset.api);

    // Each row button opens its dialog (#<kind>-dialog, -name, -errors, -confirm) and calls the API on confirm.
    const confirmEach = (kind, action, doneMessage) => document.querySelector(`#${kind}-dialog`) && window.adminDialogs.confirmEach({
        buttons: `.${kind}-campaign`,
        dialog: document.querySelector(`#${kind}-dialog`),
        name: document.querySelector(`#${kind}-name`),
        nameKey: "name",
        errors: document.querySelector(`#${kind}-errors`),
        confirm: document.querySelector(`#${kind}-confirm`),
        action,
        doneMessage
    });
    confirmEach("cancel", id => request(encodeURIComponent(id) + "/cancel", { method: "POST" }),
        name => `'${name}' 발송을 취소했습니다.`);
    confirmEach("stop", id => request(encodeURIComponent(id) + "/stop", { method: "POST" }),
        name => `'${name}' 발송을 중지했습니다.`);
    confirmEach("recall", id => request(encodeURIComponent(id) + "/recall", { method: "POST" }),
        name => `'${name}' 발송 회수를 시작했습니다. 큐가 곧 지웁니다.`);
    confirmEach("delete", id => request(encodeURIComponent(id), { method: "DELETE" }),
        name => `'${name}' 발송을 삭제했습니다.`);
})();
