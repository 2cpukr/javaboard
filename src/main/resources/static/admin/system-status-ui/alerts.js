"use strict";

// The system status page's admin alerts: "확인" marks one as seen after the confirm dialog (data-id is its id).
const request = window.adminApi.client("../api/admin/system-status/alerts");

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
