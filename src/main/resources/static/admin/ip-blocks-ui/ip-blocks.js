"use strict";

const request = window.adminApi.client("../api/admin/ip-blocks");

// The reasons to press: one fills the box, pressed again it empties it. Typing the same word marks it too.
const reasonBox = document.querySelector("#block-reason");
const reasonButtons = [...document.querySelectorAll("#block-reasons button")];

function markReason() {
    for (const button of reasonButtons) {
        button.setAttribute("aria-pressed", String(button.textContent === reasonBox.value.trim()));
    }
}

reasonBox.addEventListener("input", markReason);
for (const button of reasonButtons) {
    button.addEventListener("click", () => {
        reasonBox.value = button.getAttribute("aria-pressed") === "true" ? "" : button.textContent;
        reasonBox.dispatchEvent(new Event("input", { bubbles: true }));
    });
}

window.adminDialogs.editor({
    dialog: document.querySelector("#block-dialog"),
    title: document.querySelector("#block-title"),
    titles: { create: "IP 등록", edit: "IP 차단 수정" },
    createButton: "#open-create",
    editButtons: ".edit-block",
    errors: document.querySelector("#block-errors"),
    submit: document.querySelector("#block-submit"),
    labels: { address: "IP 주소·대역", reason: "사유", expiresOn: "막는 마지막 날" },
    fill(fields, data) {
        if (data) {
            fields.address.value = data.address;
            fields.reason.value = data.reason ?? "";
            fields.expiresOn.value = data.expiresOn ?? "";
        }
        markReason();
    },
    save: (id, fields) => request(id ? encodeURIComponent(id) : "", {
        method: id ? "PUT" : "POST",
        json: { address: fields.address.value, reason: fields.reason.value, expiresOn: fields.expiresOn.value || null }
    }),
    doneMessage: (fields, adding, saved) => `IP ${saved?.address ?? fields.address.value.trim()} 차단을 ${adding ? "등록" : "수정"}했습니다.`
});

// "차단 사유", the reasons to press: the whole list is saved at once.
window.adminDialogs.editor({
    dialog: document.querySelector("#reasons-dialog"),
    title: document.querySelector("#reasons-title"),
    titles: { edit: "차단 사유" },
    editButtons: "#open-reasons",
    errors: document.querySelector("#reasons-errors"),
    submit: document.querySelector("#reasons-submit"),
    labels: { reasons: "사유" },
    fill(fields, data) {
        fields.reasons.value = data.reasons ?? "";
    },
    save: (id, fields) => request(id, { method: "PUT", json: { reasons: fields.reasons.value } }),
    doneMessage: () => "차단 사유를 저장했습니다."
});

// "차단하면 안 되는 IP": the whole list is saved at once.
window.adminDialogs.editor({
    dialog: document.querySelector("#protected-dialog"),
    title: document.querySelector("#protected-title"),
    titles: { edit: "차단하면 안 되는 IP" },
    editButtons: "#open-protected",
    errors: document.querySelector("#protected-errors"),
    submit: document.querySelector("#protected-submit"),
    labels: { addresses: "IP 주소·대역과 사유" },
    fill(fields, data) {
        fields.addresses.value = data.addresses ?? "";
    },
    save: (id, fields) => request(id, { method: "PUT", json: { addresses: fields.addresses.value } }),
    doneMessage: () => "차단하면 안 되는 IP를 저장했습니다."
});

window.adminDialogs.confirmDelete({
    buttons: ".delete-block",
    action: id => request(encodeURIComponent(id), { method: "DELETE" }),
    doneMessage: name => `IP ${name} 차단을 풀었습니다.`
});
