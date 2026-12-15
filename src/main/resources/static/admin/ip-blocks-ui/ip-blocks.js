"use strict";

const request = window.adminApi.client("../api/admin/ip-blocks");

window.adminDialogs.editor({
    dialog: document.querySelector("#block-dialog"),
    title: document.querySelector("#block-title"),
    titles: { create: "IP 등록", edit: "IP 차단 수정" },
    createButton: "#open-create",
    editButtons: ".edit-block",
    errors: document.querySelector("#block-errors"),
    submit: document.querySelector("#block-submit"),
    labels: { address: "IP 주소 · 대역", reason: "사유", expiresOn: "차단 종료일" },
    fill(fields, data) {
        if (data) {
            fields.address.value = data.address;
            fields.reason.value = data.reason ?? "";
            fields.expiresOn.value = data.expiresOn ?? "";
        }
    },
    save: (id, fields) => request(id ? encodeURIComponent(id) : "", {
        method: id ? "PUT" : "POST",
        json: { address: fields.address.value, reason: fields.reason.value, expiresOn: fields.expiresOn.value || null }
    }),
    doneMessage: (fields, adding, saved) => `IP ${saved?.address ?? fields.address.value.trim()} 차단을 ${adding ? "등록" : "수정"}했습니다.`
});

window.adminDialogs.confirmEach({
    buttons: ".delete-block",
    dialog: document.querySelector("#delete-dialog"),
    name: document.querySelector("#delete-name"),
    nameKey: "name",
    errors: document.querySelector("#delete-errors"),
    confirm: document.querySelector("#delete-confirm"),
    action: id => request(encodeURIComponent(id), { method: "DELETE" }),
    doneMessage: name => `IP ${name} 차단을 풀었습니다.`
});

// "차단" links from other screens (e.g. MCP calls by address) open the add dialog with ?ip= filled in; the address is
// dropped from the page address first so the reload after saving does not open the dialog again.
const prefill = new URLSearchParams(location.search).get("ip");
if (prefill) {
    history.replaceState(null, "", location.pathname);
    const create = document.querySelector("#open-create");
    if (create && !create.disabled) {
        create.click();
        document.querySelector("#block-dialog form").elements.address.value = prefill;
    }
}
