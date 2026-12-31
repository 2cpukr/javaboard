"use strict";

// The 차단 알림 and 시스템 알림 pages (admin/alerts): "확인" marks one as seen after the confirm dialog (data-id is its id).
const request = window.adminApi.client(`../api/admin/${document.querySelector("#admin-alerts").dataset.menu}`);

window.adminDialogs.confirmEach({
    buttons: ".confirm-alert",
    dialog: document.querySelector("#alert-dialog"),
    name: document.querySelector("#alert-name"),
    nameKey: "name",
    errors: document.querySelector("#alert-errors"),
    confirm: document.querySelector("#alert-confirm"),
    action: id => request(`${encodeURIComponent(id)}/confirm`, { method: "POST" }),
    doneMessage: name => `알림 "${name}"을(를) 확인했습니다.`
});
