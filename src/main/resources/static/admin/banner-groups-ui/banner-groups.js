"use strict";

const request = window.adminApi.client("../api/admin/banner-groups");
const form = document.querySelector("#group-form");

const COLUMN = "HOME_COLUMN";
const layoutOf = page => page?.querySelector("#group-dialog")?.dataset.homeLayout;
let layout = layoutOf(document) ?? "";
let home = places();

function places() {
    return window.homePlaces.start(layout, () => form.elements.code.value.trim());
}

// A box for each place on each device that has it (value "HOME_TOP:PC"): one ticked or not leaves the other devices alone.
const boxes = [...form.elements.slots];
const spot = (slot, device) => `${slot}:${device.toUpperCase()}`;
const box = (slot, device) => boxes.find(one => one.value === spot(slot, device));
const partsOf = ({ value }) => ({ slot: value.split(":")[0], device: value.split(":")[1].toLowerCase() });
const ticked = () => boxes.filter(one => one.checked);
const slots = device => ticked().map(partsOf).filter(one => one.device === device).map(one => one.slot);
const { SCREENS } = window.placeMap;

// Where the group's banners will show: the site's pages with every place named (banners-ui/place-map.js), its own marked,
// and on the home page also the gaps between its boxes (banners-ui/home-places.js). Pressing a place is ticking it for the
// device shown in the form's list, which holds the choice for every page and device.
const namesOn = page => new Map([...page.querySelectorAll(".edit-group")].map(({ dataset }) => [dataset.code, dataset.name]));
let names = namesOn(document);
let saved = null; // The places of the group being changed as the server has them.
let revision = null; // What the group was then (BannerGroupAdminView), sent back so that saving puts nothing older over it.
let looked = null; // The slot ticked last, and the device of the box ticked or not last.
let turned = null;
const map = window.placeMap.start(document.querySelector("#group-dialog"), {
    fields: [document.querySelector("#group-slots"), form.elements.code],
    slots,
    code: () => form.elements.code.value.trim(),
    look: () => looked,
    turn() {
        const device = turned;
        turned = null; // Once: another device may be turned to by its button.
        return device;
    },
    shows(device) {
        shown = device;
        document.querySelectorAll("#group-slots [data-screen]").forEach(cell => cell.classList.toggle("bg-indigo-50", cell.dataset.screen === device));
    },
    has: place => place.dataset.slot === COLUMN ? own(place) && home.has(place) : Boolean(box(place.dataset.slot, shown)?.checked),
    count: (slot, device) => slot === COLUMN ? home.count(device) : 1,
    nameOf: code => names.get(code),
    pick(place, device) {
        // Another group's place between the boxes is not this group's: only the gaps are.
        if (place.dataset.slot === COLUMN) {
            return false;
        }
        const one = box(place.dataset.slot, device);
        one.checked = !one.checked;
        looked = one.checked ? place.dataset.slot : null;
        return true;
    },
    refuses: place => `'${names.get(place.dataset.group) ?? place.dataset.group}' 그룹의 자리입니다. 이 그룹은 상자 사이의 점선 자리를 누르세요.`,
    arrange: (page, device) => home.arrange(page, device),
    press(target) {
        if (target.closest(`.site-slot[data-slot="${COLUMN}"]`) && !own(target.closest(".site-slot")) || !home.press(target)) {
            return false;
        }
        box(COLUMN, shown).checked = home.count(shown) > 0;
        looked = null;
        return true;
    },
    items(held, here, place, device) {
        const column = place.dataset.slot === COLUMN;
        const was = Boolean(saved) && (column ? own(place) && !home.added(place) : saved.includes(spot(place.dataset.slot, device)));
        if (!here && !was) {
            return [];
        }
        const words = map.words(!here ? "뺀 자리 (저장 전)" : was || !saved ? "✓ 이 그룹의 자리" : "✓ 더한 자리 (저장 전)");
        words.classList.add(here ? "place-mine" : "place-left");
        return [words];
    },
    draws: () => true,
    note: (device, page) => !form.elements.active.checked ? "비활성 그룹이라 저장해도 배너가 나오지 않습니다."
        : page === "HOME" && home.value()?.added.length ? "저장하면 첫 화면 배치(home.rows)에 이 자리가 적힙니다. 그 뒤로는 배치에 적힌 상자만 나오니, 새 게시판은 사이트 설정에 더해 주세요."
        : `${SCREENS[device]}에 나올 자리를 고르는 중입니다. 누르면 더해지고 다시 누르면 빠집니다. ${Object.keys(SCREENS).filter(one => one !== device).map(one => SCREENS[one]).join("과 ")}의 자리는 그대로입니다.`
});
let shown = "pc"; // The device on the map.
const own = place => place.dataset.group === form.elements.code.value.trim();

// What the choice means, whichever page is beside the form: devices that show none of it, and rooms of different sizes.
function tellChoice() {
    const chosen = ticked().map(one => map.place(partsOf(one).slot));
    form.elements.homePlaces.value = JSON.stringify(home.value());
    for (const { slot, device } of boxes.map(partsOf).filter(one => one.slot === COLUMN)) {
        box(slot, device).closest("label").querySelector(".slot-places").textContent = home.count(device) > 1 ? `${home.count(device)}곳` : "";
    }
    const none = Object.keys(SCREENS).filter(device => !slots(device).length).map(device => SCREENS[device]);
    const rooms = new Set(ticked().map(one => one.dataset.room));
    const sizes = rooms.size > 1 ? `고른 위치의 칸 크기가 서로 다릅니다(${[...rooms].join(", ")}). 같은 그림이 칸마다 다른 크기로 나오고${chosen.some(place => place.size) ? ", 머리글 칸은 비율이 안 맞으면 옆이 빕니다" : " 좁은 칸에서는 작아집니다"}. 그림을 따로 쓰려면 그룹을 나누세요.` : "";
    document.querySelector("#slots-note").textContent = chosen.length
        ? [none.length ? `${none.join("·")}에는 고른 위치가 없어 나오지 않습니다.` : "", sizes].filter(Boolean).join("\n") : "";
}

// Before the map's own listener paints the choice.
document.querySelector("#group-slots").addEventListener("change", event => {
    if (event.target.name === "slots") {
        const { slot, device } = partsOf(event.target);
        looked = event.target.checked ? slot : null;
        turned = device;
        if (slot === COLUMN) {
            home.all(event.target.checked, device);
        }
    }
    tellChoice();
}, true);
form.elements.active.addEventListener("change", map.paint);

window.adminDialogs.editor({
    dialog: document.querySelector("#group-dialog"),
    title: document.querySelector("#group-title"),
    titles: { create: "그룹 등록", edit: "배너 그룹 수정" },
    createButton: "#open-create",
    editButtons: ".edit-group",
    errors: document.querySelector("#group-errors"),
    submit: document.querySelector("#group-submit"),
    labels: { code: "코드", name: "이름", description: "설명", slots: "표시 위치", sortOrder: "정렬 순서", active: "활성", homePlaces: "첫 화면 자리" },
    readonlyWhenEditing: ["code"],
    fresh: true,
    fill(fields, data, page) {
        saved = data ? data.places.split(",") : null;
        revision = data?.revision ?? null;
        looked = turned = null;
        names = namesOn(page);
        layout = layoutOf(page);
        home = places();
        if (data) {
            boxes.forEach(one => { one.checked = saved.includes(one.value); });
            fields.code.value = data.code;
            fields.name.value = data.name;
            fields.description.value = data.description ?? "";
            fields.sortOrder.value = data.sortOrder;
            fields.active.checked = data.active === "true";
        }
        tellChoice();
        map.open();
    },
    save: (id, fields) => request(id ? encodeURIComponent(id) : "", {
        method: id ? "PUT" : "POST",
        json: {
            slots: ticked().map(one => one.value), code: fields.code.value, name: fields.name.value,
            description: fields.description.value, sortOrder: fields.sortOrder.value, active: fields.active.checked,
            homePlaces: home.value(), revision
        }
    }),
    doneMessage: (fields, adding) => `배너 그룹 '${fields.name.value.trim()}'을(를) ${adding ? "등록" : "수정"}했습니다.`,
    // Saving may have changed the home page's layout: the next places are chosen in the one the site has now.
    async stays(group) {
        const before = saved ?? [];
        saved = group.places.split(",");
        const between = [...before, ...saved].some(one => one.startsWith(COLUMN));
        revision = group.revision;
        looked = null;
        form.elements.code.value = group.code; // Chosen by the server when it was left empty.
        names.set(group.code, group.name);
        const now = between && layoutOf(await window.adminApi.pageNow()) || layout;
        if (now === layout) {
            home.clear();
        } else {
            layout = now;
            home = places();
            map.reload();
        }
        tellChoice();
        map.paint();
    }
});

window.adminDialogs.confirmDelete({
    buttons: ".delete-group",
    action: id => request(encodeURIComponent(id), { method: "DELETE" }),
    doneMessage: name => `배너 그룹 '${name}'을(를) 삭제했습니다.`
});

// From the banner slots screen (자리 고르기).
window.adminDialogs.fromAddress("group-", id =>
    document.querySelector(`.edit-group[data-id="${CSS.escape(id)}"]`)?.click());
