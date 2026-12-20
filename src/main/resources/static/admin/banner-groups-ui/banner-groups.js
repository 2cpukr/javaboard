"use strict";

const request = window.adminApi.client("../api/admin/banner-groups");

window.adminDialogs.editor({
    dialog: document.querySelector("#group-dialog"),
    title: document.querySelector("#group-title"),
    titles: { create: "그룹 등록", edit: "배너 그룹 수정" },
    createButton: "#open-create",
    editButtons: ".edit-group",
    errors: document.querySelector("#group-errors"),
    submit: document.querySelector("#group-submit"),
    labels: { code: "코드", name: "이름", description: "설명", slot: "표시 위치", sortOrder: "정렬 순서", active: "활성" },
    readonlyWhenEditing: ["code"],
    fill(fields, data) {
        if (data) {
            fields.slot.value = data.slot;
            fields.code.value = data.code;
            fields.name.value = data.name;
            fields.description.value = data.description ?? "";
            fields.sortOrder.value = data.sortOrder;
            fields.active.checked = data.active === "true";
        }
    },
    save: (id, fields) => request(id ? encodeURIComponent(id) : "", {
        method: id ? "PUT" : "POST",
        json: {
            slot: fields.slot.value, code: fields.code.value, name: fields.name.value,
            description: fields.description.value, sortOrder: fields.sortOrder.value, active: fields.active.checked
        }
    }),
    doneMessage: (fields, adding) => `배너 그룹 '${fields.name.value.trim()}'을(를) ${adding ? "등록" : "수정"}했습니다.`
});

window.adminDialogs.confirmDelete({
    buttons: ".delete-group",
    action: id => request(encodeURIComponent(id), { method: "DELETE" }),
    doneMessage: name => `배너 그룹 '${name}'을(를) 삭제했습니다.`
});
