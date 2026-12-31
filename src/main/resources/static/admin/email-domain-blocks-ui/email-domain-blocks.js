"use strict";

const request = window.adminApi.client("../api/admin/email-domain-blocks");

// Adding takes several domains (one per line); domains already blocked are skipped and named in the notice.
function addedMessage(saved) {
    const added = saved?.added ?? [];
    const skipped = saved?.skipped ?? [];
    const parts = [];
    if (added.length) {
        parts.push(`도메인 ${added.length}개(${added.slice(0, 5).join(", ")}${added.length > 5 ? " 외" : ""})를 차단했습니다.`);
    }
    if (skipped.length) {
        parts.push(`이미 등록된 ${skipped.length}개(${skipped.slice(0, 5).join(", ")}${skipped.length > 5 ? " 외" : ""})는 건너뛰었습니다.`);
    }
    return parts.join(" ");
}

window.adminDialogs.editor({
    dialog: document.querySelector("#block-dialog"),
    title: document.querySelector("#block-title"),
    titles: { create: "도메인 등록", edit: "이메일 도메인 차단 수정" },
    createButton: "#open-create",
    editButtons: ".edit-block",
    errors: document.querySelector("#block-errors"),
    submit: document.querySelector("#block-submit"),
    labels: { domains: "도메인", reason: "사유", expiresOn: "막는 마지막 날" },
    fill(fields, data) {
        if (data) {
            fields.domains.value = data.domain;
            fields.reason.value = data.reason ?? "";
            fields.expiresOn.value = data.expiresOn ?? "";
        }
    },
    save: (id, fields) => request(id ? encodeURIComponent(id) : "", {
        method: id ? "PUT" : "POST",
        json: { domains: fields.domains.value, reason: fields.reason.value, expiresOn: fields.expiresOn.value || null }
    }),
    doneMessage: (fields, adding, saved) => adding ? addedMessage(saved) : `도메인 ${saved?.domain} 차단을 수정했습니다.`
});

window.adminDialogs.confirmDelete({
    buttons: ".delete-block",
    action: id => request(encodeURIComponent(id), { method: "DELETE" }),
    doneMessage: name => `도메인 ${name} 차단을 풀었습니다.`
});
