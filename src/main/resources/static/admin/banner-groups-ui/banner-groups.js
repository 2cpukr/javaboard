"use strict";

const request = window.adminApi.client("../api/admin/banner-groups");
const form = document.querySelector("#group-form");

// Where the group's banners will show: the site's pages with every place named (banners-ui/place-map.js), its own marked.
const map = window.placeMap.start(document.querySelector("#group-dialog"), {
    fields: [form.elements.slot, form.elements.code],
    slot: () => form.elements.slot.value,
    code: () => form.elements.code.value.trim(),
    pick(place) {
        form.elements.slot.value = place.dataset.slot;
        return true;
    },
    items(held, here) {
        const box = map.words("이 그룹의 배너가 나올 자리");
        box.classList.add("place-mine");
        return here ? [box] : [];
    },
    draws: () => true,
    note: () => form.elements.active.checked ? null : "비활성 그룹이라 저장해도 배너가 나오지 않습니다."
});

function showAbout() {
    for (const about of document.querySelectorAll(".slot-about")) {
        about.hidden = about.dataset.slot !== form.elements.slot.value;
    }
}

form.elements.slot.addEventListener("change", showAbout);
form.elements.active.addEventListener("change", map.paint);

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
        showAbout();
        map.open();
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

// From the banner slots screen (자리 바꾸기).
window.adminDialogs.fromAddress("group-", id =>
    document.querySelector(`.edit-group[data-id="${CSS.escape(id)}"]`)?.click());
