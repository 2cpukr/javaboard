"use strict";

const request = window.adminApi.client("../api/admin/board-groups");

window.adminDialogs.editor({
    dialog: document.querySelector("#group-dialog"),
    title: document.querySelector("#group-title"),
    titles: { create: "그룹 등록", edit: "게시판 그룹 수정" },
    createButton: "#open-create",
    editButtons: ".edit-group",
    errors: document.querySelector("#group-errors"),
    submit: document.querySelector("#group-submit"),
    labels: { code: "영문 이름", name: "이름", active: "그룹 열기" },
    readonlyWhenEditing: ["code"],
    fill(fields, data) {
        if (data) {
            fields.code.value = data.code;
            fields.name.value = data.name;
            fields.active.checked = data.active === "true";
        }
    },
    save: (id, fields) => request(id ? encodeURIComponent(id) : "", {
        method: id ? "PUT" : "POST",
        json: { code: fields.code.value, name: fields.name.value, active: fields.active.checked }
    }),
    doneMessage: (fields, adding) => `게시판 그룹 '${fields.name.value.trim()}'을(를) ${adding ? "등록" : "수정"}했습니다.`,
    stays(group) {
        document.querySelector("#group-dialog form").elements.name.value = group.name;
    }
});

window.adminDialogs.confirmDelete({
    buttons: ".delete-group",
    action: id => request(encodeURIComponent(id), { method: "DELETE" }),
    doneMessage: name => `게시판 그룹 '${name}'을(를) 삭제했습니다.`
});

window.adminAcl.attach(".edit-acl");

// ▲▼ on a group or on a board in it: one place up or down, saved at once.
window.adminApi.moveButtons(request, { buttons: ".move-group", row: ".board-group-row", path: id => `${id}/place` });
window.adminApi.moveButtons(request, { buttons: ".board-order-row .move-item", row: ".board-order-row", path: id => `boards/${id}/place` });
