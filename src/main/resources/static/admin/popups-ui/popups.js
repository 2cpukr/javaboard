"use strict";

// The popup list (admin/popups.html): its order (▲▼), switching a popup on or off and deleting one after confirming.
const request = window.adminApi.client("../api/admin/popups");

window.adminApi.moveButtons(request, { buttons: ".move-popup", row: "tr", path: id => `${id}/place` });

window.adminApi.switches(".row-on", {
    save: box => request(`${box.closest("tr").dataset.id}/on`, { method: "PUT", json: { on: box.checked } }),
    what: box => `팝업 '${box.dataset.name}'을(를)`
});

window.adminDialogs.confirmDelete({
    buttons: ".delete-popup",
    action: id => request(encodeURIComponent(id), { method: "DELETE" }),
    doneMessage: name => `팝업 '${name}'을(를) 삭제했습니다.`
});
