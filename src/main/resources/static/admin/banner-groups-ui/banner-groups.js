"use strict";

const request = window.adminApi.client("../api/admin/banner-groups");
const form = document.querySelector("#group-form");

const COLUMN = "HOME_COLUMN";
const home = window.homePlaces.start(document.querySelector("#group-dialog").dataset.homeLayout ?? "", () => form.elements.code.value.trim());

const keepPlace = () => { form.elements.homePlace.value = JSON.stringify(home.value()); };
const dropPlace = () => { home.clear(); keepPlace(); };

// Choosing another place in the list drops the pressed gap (before the map below is painted again).
form.elements.slot.addEventListener("change", () => form.elements.slot.value === COLUMN || dropPlace());

// Where the group's banners will show: the site's pages with every place named (banners-ui/place-map.js), its own marked,
// and on the home page also the gaps between its boxes (banners-ui/home-places.js).
const names = new Map([...document.querySelectorAll(".edit-group")].map(({ dataset }) => [dataset.code, dataset.name]));
let saved = null; // The group being changed as the list has it.
const map = window.placeMap.start(document.querySelector("#group-dialog"), {
    fields: [form.elements.slot, form.elements.code],
    slot: () => form.elements.slot.value,
    code: () => form.elements.code.value.trim(),
    nameOf: code => names.get(code),
    pick(place) {
        // Another group's place between the boxes is not this group's: only the gaps are.
        if (place.dataset.slot === COLUMN) {
            return false;
        }
        dropPlace();
        form.elements.slot.value = place.dataset.slot;
        return true;
    },
    refuses: place => `'${names.get(place.dataset.group) ?? place.dataset.group}' 그룹의 자리입니다. 이 그룹은 상자 사이의 '왼쪽 반 칸', '긴 배너', '오른쪽 반 칸' 가운데 하나를 누르세요.`,
    arrange: home.arrange,
    press(target) {
        const pressed = home.press(target);
        if (pressed) {
            form.elements.slot.value = COLUMN;
            keepPlace();
        }
        return pressed;
    },
    items(held, here) {
        const moved = home.value() || saved && form.elements.slot.value !== saved.slot;
        const box = map.words(saved && moved ? "옮길 자리 (아직 저장 안 됨)" : "이 그룹의 배너가 나올 자리");
        box.classList.add("place-mine");
        return here ? [box] : [];
    },
    draws: () => true,
    note: () => !form.elements.active.checked ? "비활성 그룹이라 저장해도 배너가 나오지 않습니다."
        : home.value() ? "저장하면 첫 화면 배치(home.rows)에 이 자리가 적힙니다. 그 뒤로는 배치에 적힌 상자만 나오니, 새 게시판은 사이트 설정에 더해 주세요."
        : null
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
    labels: { code: "코드", name: "이름", description: "설명", slot: "표시 위치", sortOrder: "정렬 순서", active: "활성", homePlace: "첫 화면 자리" },
    readonlyWhenEditing: ["code"],
    fill(fields, data) {
        saved = data;
        dropPlace();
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
            description: fields.description.value, sortOrder: fields.sortOrder.value, active: fields.active.checked,
            homePlace: fields.slot.value === COLUMN ? home.value() : null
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
