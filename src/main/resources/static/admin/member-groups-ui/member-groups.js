"use strict";

const request = window.adminApi.client("../api/admin/member-groups");
const activeField = document.querySelector("#group-active");

window.adminDialogs.editor({
    dialog: document.querySelector("#group-dialog"),
    title: document.querySelector("#group-title"),
    titles: { create: "신규 그룹 등록", edit: "회원그룹 수정" },
    createButton: "#open-create",
    editButtons: ".edit-group",
    errors: document.querySelector("#group-errors"),
    submit: document.querySelector("#group-submit"),
    labels: { code: "코드", name: "이름", description: "설명", active: "활성" },
    readonlyWhenEditing: ["code"],
    fill(fields, data) {
        activeField.hidden = !data;
        if (data) {
            fields.code.value = data.code;
            fields.name.value = data.name;
            fields.description.value = data.description ?? "";
            fields.active.checked = data.active === "true";
        }
    },
    save: (id, fields) => id
        ? request(encodeURIComponent(id), {
            method: "PUT",
            json: { name: fields.name.value, description: fields.description.value, active: fields.active.checked }
        })
        : request("", {
            method: "POST",
            json: { code: fields.code.value, name: fields.name.value, description: fields.description.value }
        }),
    doneMessage: (fields, adding) => `회원그룹 '${fields.name.value.trim()}'을(를) ${adding ? "등록" : "수정"}했습니다.`
});

window.adminDialogs.confirmEach({
    buttons: ".delete-group",
    dialog: document.querySelector("#delete-dialog"),
    name: document.querySelector("#delete-name"),
    nameKey: "name",
    errors: document.querySelector("#delete-errors"),
    confirm: document.querySelector("#delete-confirm"),
    action: id => request(encodeURIComponent(id), { method: "DELETE" }),
    doneMessage: name => `회원그룹 '${name}'을(를) 삭제했습니다.`
});

// ▲▼: one place up or down, then the list again in its new order.
for (const button of document.querySelectorAll(".group-row .move-item")) {
    button.addEventListener("click", async () => {
        const id = button.closest(".group-row").dataset.id;
        button.disabled = true;
        try {
            await request(`${encodeURIComponent(id)}/place`, { method: "PATCH", json: { direction: button.dataset.direction } });
            window.location.reload();
        } catch (error) {
            button.disabled = false;
            window.adminNotice.show(error.message);
        }
    });
}
