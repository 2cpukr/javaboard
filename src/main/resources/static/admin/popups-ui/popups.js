"use strict";

// The popup list (admin/popups.html): its order (▲▼) and deleting a popup after confirming.
const request = window.adminApi.client("../api/admin/popups");

window.adminApi.moveButtons(request, { buttons: ".move-popup", row: "tr", path: id => `${id}/place` });

window.adminDialogs.confirmDelete({
    buttons: ".delete-popup",
    action: id => request(encodeURIComponent(id), { method: "DELETE" }),
    doneMessage: name => `팝업 '${name}'을(를) 삭제했습니다.`
});
