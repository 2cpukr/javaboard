"use strict";

// The popup list (admin/popups.html): its order (▲▼), switching a popup on or off (asking before one that is
// shown now stops) and deleting one after confirming.
const request = window.adminApi.client("../api/admin/popups");

window.adminApi.moveButtons(request, { buttons: ".move-popup", row: "tr", path: id => `${id}/place` });

window.adminApi.switches(".row-on", {
    asks: box => box.checked || box.closest("tr").dataset.status !== "LIVE"
        || window.askBox(box, "끄면 이 팝업이 멈추고 사이트에 더 나오지 않습니다. 끌까요?"),
    save: box => request(`${box.closest("tr").dataset.id}/on`, { method: "PUT", json: { on: box.checked } }),
    what: box => `팝업 '${box.dataset.name}'을(를)`
});

window.adminDialogs.confirmDelete({
    buttons: ".delete-popup",
    action: id => request(encodeURIComponent(id), { method: "DELETE" }),
    doneMessage: name => `팝업 '${name}'을(를) 삭제했습니다.`
});
